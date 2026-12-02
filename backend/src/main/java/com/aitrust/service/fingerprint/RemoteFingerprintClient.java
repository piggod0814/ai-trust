package com.aitrust.service.fingerprint;

import com.aitrust.config.AiTrustProperties;
import com.aitrust.dto.FingerprintResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

/**
 * 调用队友（张程昊）的 FastAPI 指纹服务。
 *
 * 【接口实况】2026-10-28 实测，服务版本 v2.0.0，只有一个统一入口：
 *
 *   POST /api/fingerprint   Content-Type: multipart/form-data
 *   参数：file_a（图片或文本二选一）、file_b、text、text_b
 *
 *   传 1 个 → data.action = "fingerprint"，返回指纹
 *   传 2 个 → data.action = "compare"，额外返回 similarity
 *
 *   返回结构：
 *   {
 *     "code": 0, "msg": "ok",
 *     "data": {
 *       "modality": "image", "action": "fingerprint", "count": 1,
 *       "model": "...clip-vit-base-patch32",
 *       "fingerprints": [
 *         { "index":1, "filename":"img14.jpg", "dim":512, "norm":1.0,
 *           "bytes":2048, "vector_hex":"2c6449...bc" }      ← 4096 个字符
 *       ],
 *       "compare": { "similarity":1.0, "is_same_source":true, "verdict":"SAME",
 *                    "threshold":0.8726, "strong_threshold":0.93 }   ← 仅 compare 时出现
 *     }
 *   }
 *
 * 【为什么不用 compare 接口做查证】
 * 队友的 compare 是「两张图直接比」，一次只能比一对。
 * 而我们的查证场景是「一张图 vs 库里 N 条历史记录」，用 compare 就要发 N 次请求
 * （实测单次 18～26 秒，N=100 时不可接受）。
 * 所以正确做法是：本服务只取指纹向量，相似度在本地用余弦相似度算（幂等、毫秒级），
 * 拿到候选集之后再去链上核对 key。这也是需求文档里「链下检索 + 链上验证」的落地方式。
 */
@Service
public class RemoteFingerprintClient implements FingerprintClient {

    private static final Logger log = LoggerFactory.getLogger(RemoteFingerprintClient.class);

    private final AiTrustProperties props;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public RemoteFingerprintClient(AiTrustProperties props) {
        this.props = props;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.getFingerprint().getConnectTimeout());
        factory.setReadTimeout(props.getFingerprint().getReadTimeout());
        this.restTemplate = new RestTemplate(factory);
    }

    @Override
    public String algorithm() {
        return "CLIP-ViT-B/32-512d";
    }

    @Override
    public FingerprintResult image(byte[] bytes, String filename) {
        AiTrustProperties.Fingerprint cfg = props.getFingerprint();
        String url = cfg.getBaseUrl() + cfg.getPath();

        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        // 匿名子类是为了让 RestTemplate 填上 filename，否则服务端收到的文件名是 null
        form.add("file_a", new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        });

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        HttpEntity<MultiValueMap<String, Object>> request = new HttpEntity<>(form, headers);

        String body;
        try {
            ResponseEntity<String> resp = restTemplate.postForEntity(url, request, String.class);
            body = resp.getBody();
        } catch (ResourceAccessException e) {
            // 连不上 / 读超时，是最常见的现场故障，单独给一句人话提示
            throw new FingerprintException(
                    "指纹服务不可用（" + url + "）。请确认队友的 FastAPI 已启动，"
                            + "且模型已加载完成。原始错误：" + e.getMessage(), e);
        } catch (Exception e) {
            throw new FingerprintException("调用指纹服务失败：" + e.getMessage(), e);
        }

        return parse(body, url);
    }

    /** 解析返回体，并把所有可能出错的点都显式检查一遍，避免脏数据流到链上 */
    private FingerprintResult parse(String body, String url) {
        if (body == null || body.isBlank()) {
            throw new FingerprintException("指纹服务返回空响应：" + url);
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(body);
        } catch (Exception e) {
            throw new FingerprintException("指纹服务返回的不是合法 JSON：" + safeSnippet(body), e);
        }

        int code = root.path("code").asInt(-1);
        if (code != 0) {
            throw new FingerprintException(
                    "指纹服务返回错误：code=" + code + ", msg=" + root.path("msg").asText(""));
        }

        JsonNode data = root.path("data");
        JsonNode list = data.path("fingerprints");
        if (!list.isArray() || list.isEmpty()) {
            throw new FingerprintException("指纹服务未返回指纹数据：action="
                    + data.path("action").asText("?") + ", 原始响应=" + safeSnippet(body));
        }

        JsonNode node = list.get(0);
        String vectorHex = node.path("vector_hex").asText("");
        int dim = node.path("dim").asInt(0);

        if (vectorHex.isEmpty()) {
            throw new FingerprintException("指纹服务返回的 vector_hex 为空");
        }

        // 维度校验：不匹配说明队友那边换了模型（比如从 B/32 换成 B/16 或 L/14）
        // 换模型意味着所有历史指纹作废，必须立刻失败而不是静默写进链里
        int expectedDim = props.getFingerprint().getExpectedDim();
        if (dim != expectedDim) {
            throw new FingerprintException("指纹维度不符：期望 " + expectedDim + "，实际 " + dim
                    + "。队友可能更换了模型，历史存证将无法互相查证，请先确认。");
        }

        // 每个 float32 = 4 字节 = 8 个十六进制字符
        int expectedLen = dim * 8;
        if (vectorHex.length() != expectedLen) {
            throw new FingerprintException("向量长度不符：期望 " + expectedLen
                    + " 个十六进制字符，实际 " + vectorHex.length());
        }

        FingerprintResult result = new FingerprintResult();
        result.setVectorHex(vectorHex);
        result.setDim(dim);
        result.setNorm(node.path("norm").asDouble(0));
        result.setModel(data.path("model").asText(""));
        result.setModality(data.path("modality").asText("image"));
        result.setFilename(node.path("filename").asText(null));

        log.info("指纹计算成功: file={}, dim={}, norm={}, model={}",
                result.getFilename(), dim, result.getNorm(), result.getModel());
        return result;
    }

    private String safeSnippet(String s) {
        if (s == null) {
            return "(null)";
        }
        return s.length() <= 300 ? s : s.substring(0, 300) + "...";
    }
}
