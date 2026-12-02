package com.aitrust.controller;

import com.aitrust.dto.ApiResponse;
import com.aitrust.dto.StoreRequest;
import com.aitrust.service.EvidenceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 存证业务对外接口。
 *
 * 两组接口，用途不同，不要混：
 *
 * 【A 组：传文件】真正的业务流程，用户只提供文件，后端负责算指纹
 *  - POST /evidence/upload         传文件 → 算指纹 → 上链存证
 *  - POST /evidence/query-by-file  传文件 → 算指纹 → 查有没有存证过
 *  - POST /evidence/similar        传文件 → 找索引里最像的几条
 *
 * 【B 组：传指纹】调试与运维用，指纹由调用方自己算好
 *  - POST /evidence/store   存证（入参是现成的指纹）
 *  - GET  /evidence/query   查证（按指纹查记录）
 *  - GET  /evidence/exists  判断指纹是否已存证
 *  - GET  /evidence/count   查链上总存证条数
 *  - POST /evidence/test    一键闭环测试（保留自测用；必须 POST，理由见方法注释）
 *
 * 所有返回都经 ApiResponse 包装成 {code, message, data}，
 * 与《接口契约_前端对接.md》保持一致。
 */
@RestController
@RequestMapping("/evidence")
public class EvidenceController {

    /** 相似检索的默认相似度下限。CLIP 向量普遍偏高（不同图也有 0.79），0.85 才有区分度 */
    private static final double DEFAULT_MIN_SIMILARITY = 0.85;

    private final EvidenceService evidenceService;

    public EvidenceController(EvidenceService evidenceService) {
        this.evidenceService = evidenceService;
    }

    // ============================================================
    //  A 组：传文件（前端主要用这三个）
    // ============================================================

    /**
     * 上传文件并上链存证。
     *
     * 用法（multipart/form-data）：
     *   file     必填，要存证的文件，≤ 20MB
     *   aiModel  选填，生成这张图的模型名
     *   creator  选填，生成方标识
     *
     * curl 示例：
     *   curl -X POST http://127.0.0.1:8080/api/evidence/upload \
     *        -F "file=@image.png" -F "aiModel=SD-XL" -F "creator=lab"
     *
     * 成功返回 fingerprintKey（64 字符，链上键）、transactionHash、blockNumber。
     * 同一内容重复上传时 alreadyExists=true，不会重复写链。
     */
    @PostMapping("/upload")
    public ApiResponse upload(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "aiModel", required = false, defaultValue = "unknown") String aiModel,
            @RequestParam(value = "creator", required = false, defaultValue = "unknown") String creator) {
        if (file == null || file.isEmpty()) {
            return ApiResponse.error(400, "请通过 form 字段 file 上传文件");
        }
        try {
            return wrap(evidenceService.upload(file.getBytes(), safeFilename(file), aiModel, creator));
        } catch (IOException e) {
            return ApiResponse.error(500, "读取上传文件失败：" + e.getMessage());
        }
    }

    /**
     * 传文件查证：这个内容有没有存证过？
     *
     * 返回语义（前端务必按这个判断，别把"没查到"做成报错）：
     *   code=0, data.found=false  → 正常结果，这个内容确实没存证过
     *   code=503                  → 指纹服务或链不可用，是故障
     */
    @PostMapping("/query-by-file")
    public ApiResponse queryByFile(
            @RequestParam(value = "file", required = false) MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ApiResponse.error(400, "请通过 form 字段 file 上传文件");
        }
        try {
            return wrap(evidenceService.queryByFile(file.getBytes(), safeFilename(file)));
        } catch (IOException e) {
            return ApiResponse.error(500, "读取上传文件失败：" + e.getMessage());
        }
    }

    /**
     * 相似内容检索：找索引里和这张图最像的存证记录。
     *
     * 参数：
     *   file           必填
     *   topK           返回条数，默认 5，上限 50
     *   minSimilarity  相似度下限，默认 0.85。CLIP 不同图也能到 0.79，低于 0.85 结果没意义
     */
    @PostMapping("/similar")
    public ApiResponse similar(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "topK", required = false, defaultValue = "5") int topK,
            @RequestParam(value = "minSimilarity", required = false) Double minSimilarity) {
        if (file == null || file.isEmpty()) {
            return ApiResponse.error(400, "请通过 form 字段 file 上传文件");
        }
        int limit = Math.max(1, Math.min(topK, 50));
        double threshold = minSimilarity == null ? DEFAULT_MIN_SIMILARITY : minSimilarity;
        try {
            return wrap(evidenceService.similar(file.getBytes(), safeFilename(file), limit, threshold));
        } catch (IOException e) {
            return ApiResponse.error(500, "读取上传文件失败：" + e.getMessage());
        }
    }

    // ============================================================
    //  B 组：传指纹（调试用）
    // ============================================================

    /**
     * 存证：调用方自己算好指纹再提交。
     *
     * 请求体示例：
     * {
     *   "contentHash": "0940120808219058",
     *   "contentType": "image",
     *   "aiModel": "StableDiffusion-v2",
     *   "creator": "platform_A",
     *   "metadata": "{\"width\":1024}"
     * }
     */
    @PostMapping("/store")
    public ApiResponse store(@RequestBody StoreRequest request) {
        if (request.getContentHash() == null || request.getContentHash().isEmpty()) {
            return ApiResponse.error(400, "contentHash 不能为空");
        }
        return wrap(evidenceService.store(
                request.getContentHash(),
                request.getContentType(),
                request.getAiModel(),
                request.getCreator(),
                request.getMetadata()
        ));
    }

    /**
     * 查证：按指纹查回存证记录。
     *
     * 用法：GET /evidence/query?hash=0940120808219058
     */
    @GetMapping("/query")
    public ApiResponse query(@RequestParam("hash") String contentHash) {
        return wrap(evidenceService.query(contentHash));
    }

    /**
     * 判断指纹是否已存证。
     *
     * 用法：GET /evidence/exists?hash=0940120808219058
     */
    @GetMapping("/exists")
    public ApiResponse exists(@RequestParam("hash") String contentHash) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exists", evidenceService.exists(contentHash));
        data.put("fingerprintKey", contentHash);
        return ApiResponse.ok(data);
    }

    /**
     * 查链上总存证条数。
     */
    @GetMapping("/count")
    public ApiResponse count() {
        BigInteger total = evidenceService.totalCount();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalCount", total.toString());
        return ApiResponse.ok(data);
    }

    /**
     * 存证列表（分页 + 筛选）。
     *
     * 用法：GET /evidence/list?page=1&size=20&aiModel=&contentType=&creator=
     *
     * 数据来自链下索引库，不是链。链上 mapping 不可遍历，拿不到全量记录，
     * 所以列表只能在库里做。点进详情时再回源链校验。
     */
    @GetMapping("/list")
    public ApiResponse list(
            @RequestParam(value = "page", required = false, defaultValue = "1") int page,
            @RequestParam(value = "size", required = false, defaultValue = "20") int size,
            @RequestParam(value = "aiModel", required = false) String aiModel,
            @RequestParam(value = "contentType", required = false) String contentType,
            @RequestParam(value = "creator", required = false) String creator) {
        return wrap(evidenceService.list(aiModel, contentType, creator, page, size));
    }

    /**
     * 对账：索引库 vs 链上状态。
     *
     * 这个接口用来证明「库只是链的副本」：
     * 库和链对不上时，以链为准，把库里的脏数据删掉。
     * 答辩时可以现场演示：手动往库里插一条假记录，调一次对账，它就被清掉了。
     */
    @GetMapping("/reconcile")
    public ApiResponse reconcile() {
        return wrap(evidenceService.reconcile());
    }

    /**
     * 一键闭环测试：存一条假数据 → 查回来 → 报总数。（自测用）
     *
     * 【必须是 POST，不能是 GET】
     * 这个方法内部调 store()，会把一条记录永久写进区块链，删不掉。
     * HTTP 规定 GET 必须是 safe 的 —— 调多少次，服务端状态都不能变。
     * 曾经写成 @GetMapping，结果任何一次手滑访问、爬虫、浏览器预加载
     * 都会往链上塞一条垃圾数据，且永远无法清除（哈希不可逆，链上不可删）。
     *
     * 自测接口的正确形态是单元测试，而不是暴露成 HTTP 接口。
     * 这里保留是因为 backend/src/test 尚无任何测试，现场排障需要一个
     * 「链能写、能读、能计数」的端到端探针。将来补上测试后应删除本方法。
     */
    @PostMapping("/test")
    public ApiResponse test() {
        Map<String, Object> result = new LinkedHashMap<>();
        String hash = "test_hash_" + System.currentTimeMillis();
        result.put("store", evidenceService.store(
                hash, "image", "StableDiffusion-v2", "platform_A", "{\"width\":1024}"));
        result.put("query", evidenceService.query(hash));
        result.put("totalCount", evidenceService.totalCount().toString());
        return ApiResponse.ok(result);
    }

    // ============================================================
    //  内部小工具
    // ============================================================

    /**
     * 把业务返回的 {success, ...} 转成统一响应包。
     *
     * 为什么不直接在 service 层返回 ApiResponse：
     * service 是业务层，不该知道 HTTP 契约长什么样。
     * 万一以后要给小程序或命令行复用，业务层不用改。
     */
    private ApiResponse wrap(Map<String, Object> result) {
        if (Boolean.TRUE.equals(result.get("success"))) {
            return ApiResponse.ok(result);
        }

        // 「链上没这条记录」是正常业务结果，不是错误。
        // 按契约返回 code=0 + found=false，让前端能区分"没存证过"和"服务故障"。
        if (Boolean.TRUE.equals(result.get("notFound"))) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("found", false);
            data.put("fingerprintKey", result.get("contentHash"));
            return ApiResponse.ok(data);
        }

        String stage = String.valueOf(result.getOrDefault("stage", ""));
        Object error = result.get("error");
        String message = error == null ? "操作失败" : String.valueOf(error);

        // 指纹服务、链这类外部依赖出问题，用 503 区别于后端自身错误，
        // 前端可以据此显示"服务未就绪，请稍后重试"而不是"系统错误"。
        int code = "fingerprint".equals(stage) ? 503 : 500;
        return ApiResponse.error(code, message, result);
    }

    /**
     * 取文件名并去掉路径部分。
     * 某些客户端会把完整路径塞进 filename（如 C:\Users\a\图片.png），
     * 直接上链既难看又泄露本地目录结构，这里统一裁掉。
     */
    private String safeFilename(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank()) {
            return "unnamed";
        }
        int idx = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        return idx >= 0 ? name.substring(idx + 1) : name;
    }
}
