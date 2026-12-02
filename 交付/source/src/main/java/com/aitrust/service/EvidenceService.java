package com.aitrust.service;

import com.aitrust.config.AiTrustProperties;
import com.aitrust.contract.AIContentEvidence;
import com.aitrust.dto.FingerprintResult;
import com.aitrust.service.fingerprint.FingerprintClient;
import com.aitrust.service.fingerprint.FingerprintException;
import com.aitrust.util.FingerprintKeyUtil;
import com.aitrust.util.VectorMath;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.fisco.bcos.sdk.v3.codec.datatypes.Type;
import org.fisco.bcos.sdk.v3.codec.datatypes.Utf8String;
import org.fisco.bcos.sdk.v3.codec.datatypes.generated.Uint256;
import org.fisco.bcos.sdk.v3.crypto.CryptoSuite;
import org.fisco.bcos.sdk.v3.model.TransactionReceipt;
import org.fisco.bcos.sdk.v3.transaction.model.exception.ContractException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 存证业务服务：负责"上链存证"和"链上查证"的核心业务逻辑。
 *
 * 它调用 AIContentEvidence 合约包装类，把合约的底层调用封装成业务友好的方法，
 * 供上层 Controller 使用。
 */
@Service
public class EvidenceService {

    private static final Logger log = LoggerFactory.getLogger(EvidenceService.class);

    /** 上传文件大小上限 20MB。超过这个量级转成 base64 传输会很慢，也没必要 */
    private static final int MAX_UPLOAD_BYTES = 20 * 1024 * 1024;

    private final BcosClientService bcosClientService;
    private final AiTrustProperties properties;
    private final FingerprintClient fingerprintClient;
    private final VectorStore vectorStore;
    private final ObjectMapper objectMapper;

    public EvidenceService(BcosClientService bcosClientService,
                           AiTrustProperties properties,
                           FingerprintClient fingerprintClient,
                           VectorStore vectorStore,
                           ObjectMapper objectMapper) {
        this.bcosClientService = bcosClientService;
        this.properties = properties;
        this.fingerprintClient = fingerprintClient;
        this.vectorStore = vectorStore;
        this.objectMapper = objectMapper;
    }

    /**
     * 获取合约包装类实例（每次现建，避免状态污染）。
     *
     * 合约地址来自配置 ai-trust.contract.address。没配就抛出明确异常，
     * 而不是拿空地址去请求链（那样报的错会非常难懂）。
     */
    private AIContentEvidence getContract() {
        String address = properties.getContract().getAddress();
        if (address == null || address.isBlank()) {
            throw new IllegalStateException(
                    "合约地址未配置：请在 application.properties 里填写 ai-trust.contract.address "
                            + "（取值来自控制台部署合约后返回的 contractAddress）");
        }
        if (bcosClientService.getClient() == null) {
            throw new IllegalStateException("链客户端未初始化：请确认节点已启动、证书配置正确");
        }
        CryptoSuite cryptoSuite = bcosClientService.getClient().getCryptoSuite();
        return new AIContentEvidence(
                bcosClientService.getClient(),
                cryptoSuite.getCryptoKeyPair(),
                address
        );
    }

    /**
     * 存证：把一段 AI 生成内容的指纹和描述信息上链。
     *
     * @return Map，包含：是否成功、交易哈希、区块高度等
     */
    public Map<String, Object> store(String contentHash, String contentType,
                                     String aiModel, String creator, String metadata) {
        Map<String, Object> result = new HashMap<>();
        try {
            AIContentEvidence contract = getContract();
            TransactionReceipt receipt = contract.store(
                    contentHash, contentType, aiModel, creator, metadata);

            // 关键：拿到回执 ≠ 上链成功。
            // 合约里的 require 失败、EVM 回滚、gas 不足，都会返回回执但状态码非 0。
            // 不校验状态就返回 success=true，会产出一条指向空记录的"成功"凭证。
            if (!receipt.isStatusOK()) {
                result.put("success", false);
                result.put("error", "上链失败：status=" + receipt.getStatus()
                        + ", msg=" + receipt.getMessage());
                log.error("存证上链失败: hash={}, status={}, msg={}",
                        contentHash, receipt.getStatus(), receipt.getMessage());
                return result;
            }

            result.put("success", true);
            result.put("transactionHash", receipt.getTransactionHash());
            result.put("blockNumber", receipt.getBlockNumber());
            result.put("contentHash", contentHash);
            log.info("存证成功: hash={}, tx={}", contentHash, receipt.getTransactionHash());
        } catch (Exception e) {
            result.put("success", false);
            result.put("error", e.getMessage());
            log.error("存证失败: hash={}", contentHash, e);
        }
        return result;
    }

    /**
     * 查证：凭指纹查回存证记录。
     *
     * @return Map，包含：是否查到了、内容类型、AI模型、生成者、元数据、时间戳
     */
    public Map<String, Object> query(String contentHash) {
        Map<String, Object> result = new HashMap<>();
        try {
            AIContentEvidence contract = getContract();
            List<Type> values = contract.query(contentHash);

            result.put("success", true);
            // found / fingerprintKey 是为了让「查到」和「没查到」的返回结构对称，
            // 前端只判断 data.found 一个字段就够了，不用写两套分支。
            result.put("found", true);
            result.put("fingerprintKey", contentHash);
            result.put("contentHash", contentHash);
            result.put("contentType", ((Utf8String) values.get(0)).getValue());
            result.put("aiModel", ((Utf8String) values.get(1)).getValue());
            result.put("creator", ((Utf8String) values.get(2)).getValue());
            result.put("metadata", ((Utf8String) values.get(3)).getValue());
            // 注意：FISCO BCOS 的 block.timestamp 单位是毫秒（不是以太坊的秒），
            // 链上实测值 1793149198508 对应 2026-10-28 08:59:58.508。
            // 前端直接 new Date(timestamp) 即可，不要再乘 1000。
            result.put("timestamp", ((Uint256) values.get(4)).getValue());
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();

            // 合约里的 require("evidence not found") 是正常的业务结果 —— 这条内容没存证过，
            // 不是系统故障。必须和"链连不上""合约地址没配"区分开，
            // 否则前端会把"没查到"渲染成红色报错，用户以为系统坏了。
            boolean notFound = msg.contains("evidence not found");

            result.put("success", false);
            result.put("notFound", notFound);
            result.put("contentHash", contentHash);
            result.put("error", msg);

            if (notFound) {
                log.info("查证结果：链上无此记录 hash={}", contentHash);
            } else {
                log.error("查证失败: hash={}", contentHash, e);
            }
        }
        return result;
    }

    /**
     * 判断某个指纹是否已存证。
     */
    public boolean exists(String contentHash) {
        try {
            AIContentEvidence contract = getContract();
            return contract.exists(contentHash);
        } catch (Exception e) {
            // 注意：这里返回 false 只代表「这次没能确认存在」，不代表「一定不存在」。
            // 配置错误、链断开都会走到这里，调用方不要把它当作权威的否定结论。
            log.error("判断存在性失败（返回的 false 不可信）: hash={}", contentHash, e);
            return false;
        }
    }

    /**
     * 查询链上总存证条数。
     */
    public BigInteger totalCount() {
        try {
            AIContentEvidence contract = getContract();
            return contract.totalCount();
        } catch (Exception e) {
            log.error("查询总数失败（返回的 0 不可信）", e);
            return BigInteger.ZERO;
        }
    }

    // ================================================================
    //  以下是「传文件」链路：文件 → 指纹 → 上链 / 查证 / 找相似
    //
    //  和上面的 store/query 的区别：
    //   上面那组接口的入参是「已经算好的指纹」，只验证链能写能读；
    //   这一组才是一条完整的业务链路，用户传一张图，后端负责算指纹。
    // ================================================================

    /**
     * 上传文件并上链存证。
     *
     * 执行顺序（顺序不能改，理由见 数据库设计.md「为什么必须这个顺序」）：
     *   算指纹 → 得到链上键 → 查重 → 上链 → 校验回执 → 向量入库
     *
     * 如果先入库再上链，一旦上链失败，库里就会留一条链上根本不存在的记录，
     * 那是最坏的情况：用户查到"已存证"，但链上查无此物。
     * 反过来先上链后入库，最坏只是少一条索引，回源链还能补上。
     */
    public Map<String, Object> upload(byte[] bytes, String filename, String aiModel, String creator) {
        Map<String, Object> result = new LinkedHashMap<>();
        String stage = "init";
        try {
            if (bytes == null || bytes.length == 0) {
                result.put("success", false);
                result.put("error", "上传文件为空");
                return result;
            }
            if (bytes.length > MAX_UPLOAD_BYTES) {
                result.put("success", false);
                result.put("error", "文件超过上限 " + (MAX_UPLOAD_BYTES / 1024 / 1024) + "MB");
                return result;
            }

            // 1) 调队友的指纹服务，拿 512 维向量
            stage = "fingerprint";
            FingerprintResult fp = fingerprintClient.image(bytes, filename);

            // 2) 向量 → 链上键（SHA-256 摘要，64 字符）
            stage = "key";
            String key = FingerprintKeyUtil.fromVectorHex(fp.getVectorHex());
            String contentType = inferContentType(filename);

            // 3) 查重：链上已有的内容不再重复写入
            stage = "exists";
            if (existsStrict(key)) {
                result.put("success", true);
                result.put("alreadyExists", true);
                result.put("fingerprintKey", key);
                result.put("contentType", contentType);
                result.put("message", "该内容已存证过，未重复写入链上");
                Map<String, Object> existing = query(key);
                if (Boolean.TRUE.equals(existing.get("success"))) {
                    result.put("record", existing);
                }
                log.info("内容已存证，跳过重复写入: key={}, file={}", key, filename);
                return result;
            }

            // 4) 上链
            stage = "store";
            String metadata = buildMetadata(fp, filename);
            Map<String, Object> storeResult = store(key, contentType, aiModel, creator, metadata);
            if (!Boolean.TRUE.equals(storeResult.get("success"))) {
                result.put("success", false);
                result.put("stage", "store");
                result.put("error", storeResult.get("error"));
                return result;
            }

            // 5) 上链成功之后才把向量放进索引区。
            //    注意 vectorStore 目前是内存实现，重启即失效，接数据库后换成写入 ai_evidence 表。
            vectorStore.put(key, fp.getVectorHex());

            result.put("success", true);
            result.put("alreadyExists", false);
            result.put("fingerprintKey", key);
            result.put("contentType", contentType);
            result.put("algorithm", fingerprintClient.algorithm());
            result.put("vectorDim", fp.getDim());
            result.put("metadata", metadata);
            result.put("transactionHash", storeResult.get("transactionHash"));
            result.put("blockNumber", storeResult.get("blockNumber"));
            return result;

        } catch (FingerprintException e) {
            // 指纹服务的问题，和链无关，单独标出来，方便现场判断是谁的锅
            result.put("success", false);
            result.put("stage", "fingerprint");
            result.put("error", e.getMessage());
            log.error("上传失败（指纹服务）: file={}", filename, e);
            return result;
        } catch (Exception e) {
            result.put("success", false);
            result.put("stage", stage);
            result.put("error", e.getMessage());
            log.error("上传失败: stage={}, file={}", stage, filename, e);
            return result;
        }
    }

    /**
     * 传一个文件，查它有没有存证过（只查，不写）。
     *
     * 返回值里 found=false 是正常业务结果（这张图确实没存证过），不是错误。
     * 前端必须能区分「没查到」和「服务故障」，所以这里 success 与 found 分开返回。
     */
    public Map<String, Object> queryByFile(byte[] bytes, String filename) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            if (bytes == null || bytes.length == 0) {
                result.put("success", false);
                result.put("error", "上传文件为空");
                return result;
            }

            FingerprintResult fp = fingerprintClient.image(bytes, filename);
            String key = FingerprintKeyUtil.fromVectorHex(fp.getVectorHex());

            result.put("success", true);
            result.put("fingerprintKey", key);
            result.put("algorithm", fingerprintClient.algorithm());

            Map<String, Object> record = query(key);
            boolean found = Boolean.TRUE.equals(record.get("success"));
            result.put("found", found);
            if (found) {
                result.put("record", record);
            } else {
                result.put("message", "链上未找到该内容的存证记录");
            }
            return result;

        } catch (FingerprintException e) {
            result.put("success", false);
            result.put("stage", "fingerprint");
            result.put("error", e.getMessage());
            log.error("按文件查证失败（指纹服务）: file={}", filename, e);
            return result;
        } catch (Exception e) {
            result.put("success", false);
            result.put("error", e.getMessage());
            log.error("按文件查证失败: file={}", filename, e);
            return result;
        }
    }

    /**
     * 找相似：拿上传的文件和索引区里所有向量比一遍，返回最像的几条。
     *
     * 这里没有调队友的 compare 接口，原因很实际：
     * compare 一次只能比一对，而我们可能有一千条历史记录。
     * 实测单次 compare 要 18～26 秒，比一千次就是几个小时，不可用。
     * 所以改成：只在服务端算一次指纹，相似度用本地余弦算（纯 CPU，毫秒级）。
     *
     * 结果的权威性怎么保证：相似度只用来"缩小范围"，最终是否可信，
     * 靠命中的 fingerprintKey 回源链上查询（下层 query 就是 eth_call）。
     * 即：链下负责找，链上负责判。索引被改坏，最多漏报，不会伪造出一条假存证。
     */
    public Map<String, Object> similar(byte[] bytes, String filename, int topK, double minSimilarity) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            if (bytes == null || bytes.length == 0) {
                result.put("success", false);
                result.put("error", "上传文件为空");
                return result;
            }

            FingerprintResult fp = fingerprintClient.image(bytes, filename);
            float[] target = VectorMath.toFloats(fp.getVectorHex());

            List<Map<String, Object>> hits = new ArrayList<>();
            for (Map.Entry<String, String> entry : vectorStore.all().entrySet()) {
                float[] candidate;
                try {
                    candidate = VectorMath.toFloats(entry.getValue());
                } catch (Exception ignore) {
                    continue;  // 单条脏数据不该拖垮整个检索
                }
                if (candidate.length != target.length) {
                    continue;  // 维度不同说明是另一套指纹体系，不可比
                }
                double sim = VectorMath.cosine(target, candidate);
                if (sim < minSimilarity) {
                    continue;
                }
                Map<String, Object> hit = new LinkedHashMap<>();
                hit.put("fingerprintKey", entry.getKey());
                hit.put("similarity", Math.round(sim * 1_000_000d) / 1_000_000d);
                hits.add(hit);
            }

            hits.sort(Comparator.comparingDouble(
                    (Map<String, Object> m) -> (Double) m.get("similarity")).reversed());
            if (hits.size() > topK) {
                hits = new ArrayList<>(hits.subList(0, topK));
            }

            // 命中项回源链上核对，确认这条存证真实存在，并补充元数据
            for (Map<String, Object> hit : hits) {
                String key = (String) hit.get("fingerprintKey");
                Map<String, Object> record = query(key);
                boolean found = Boolean.TRUE.equals(record.get("success"));
                hit.put("foundOnChain", found);
                if (found) {
                    hit.put("record", record);
                }
            }

            result.put("success", true);
            result.put("scanned", vectorStore.size());
            result.put("threshold", minSimilarity);
            result.put("matchCount", hits.size());
            result.put("matches", hits);
            return result;

        } catch (FingerprintException e) {
            result.put("success", false);
            result.put("stage", "fingerprint");
            result.put("error", e.getMessage());
            log.error("相似检索失败（指纹服务）: file={}", filename, e);
            return result;
        } catch (Exception e) {
            result.put("success", false);
            result.put("error", e.getMessage());
            log.error("相似检索失败: file={}", filename, e);
            return result;
        }
    }

    /** 查重专用：出错就抛，不像 exists() 那样吞成 false，避免把故障当成"不存在" */
    private boolean existsStrict(String contentHash) throws Exception {
        AIContentEvidence contract = getContract();
        return contract.exists(contentHash);
    }

    /**
     * 组装写进链上的元数据。
     *
     * 为什么要把算法信息写进去：一年后回头看这条记录，如果没有 algo 字段，
     * 根本不知道它是用 CLIP 512 维算的、还是早期那版 64 位感知哈希算的。
     * 换了算法，旧记录的指纹就再也查不出来了，这个字段是唯一的线索。
     */
    private String buildMetadata(FingerprintResult fp, String filename) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("algo", fingerprintClient.algorithm());
        meta.put("dim", fp.getDim());
        meta.put("norm", fp.getNorm());
        meta.put("model", modelBasename(fp.getModel()));
        meta.put("filename", filename);
        try {
            return objectMapper.writeValueAsString(meta);
        } catch (Exception e) {
            log.warn("元数据序列化失败，降级为最小字段", e);
            return "{\"algo\":\"" + fingerprintClient.algorithm() + "\"}";
        }
    }

    /**
     * 只取模型目录名。
     * 服务端返回的是它本机的绝对路径（C:\Users\34034\fingerprint\...\clip-vit-base-patch32），
     * 上链既浪费空间又泄露对方机器的目录结构，没必要。
     */
    private String modelBasename(String model) {
        if (model == null || model.isBlank()) {
            return "";
        }
        String normalized = model.replace('\\', '/');
        int idx = normalized.lastIndexOf('/');
        return idx >= 0 ? normalized.substring(idx + 1) : normalized;
    }

    /** 由文件名推断内容类型，写进链上便于分类 */
    private String inferContentType(String filename) {
        String f = filename == null ? "" : filename.toLowerCase();
        if (f.matches(".*\\.(png|jpg|jpeg|webp|bmp|gif|tif|tiff)$")) {
            return "image";
        }
        if (f.matches(".*\\.(mp4|mov|avi|mkv|webm|flv)$")) {
            return "video";
        }
        if (f.matches(".*\\.(mp3|wav|flac|aac|m4a|ogg)$")) {
            return "audio";
        }
        if (f.matches(".*\\.(txt|md|json|csv|log|html)$")) {
            return "text";
        }
        return "unknown";
    }
}
