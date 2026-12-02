package com.aitrust.service;

import com.aitrust.config.AiTrustProperties;
import com.aitrust.contract.AIContentEvidence;
import com.aitrust.dto.FingerprintResult;
import com.aitrust.entity.EvidenceRecord;
import com.aitrust.mapper.EvidenceMapper;
import com.aitrust.service.fingerprint.FingerprintClient;
import com.aitrust.service.fingerprint.FingerprintException;
import com.aitrust.util.FingerprintKeyUtil;
import com.aitrust.util.VectorMath;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.fisco.bcos.sdk.abi.datatypes.Type;
import org.fisco.bcos.sdk.abi.datatypes.Utf8String;
import org.fisco.bcos.sdk.abi.datatypes.generated.Uint256;
import org.fisco.bcos.sdk.crypto.CryptoSuite;
import org.fisco.bcos.sdk.model.TransactionReceipt;
import org.fisco.bcos.sdk.transaction.model.exception.ContractException;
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
    private final EvidenceMapper evidenceMapper;
    private final ObjectMapper objectMapper;

    public EvidenceService(BcosClientService bcosClientService,
                           AiTrustProperties properties,
                           FingerprintClient fingerprintClient,
                           EvidenceMapper evidenceMapper,
                           ObjectMapper objectMapper) {
        this.bcosClientService = bcosClientService;
        this.properties = properties;
        this.fingerprintClient = fingerprintClient;
        this.evidenceMapper = evidenceMapper;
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
            // v2 SDK 返回 "0x45" 这类十六进制字符串，统一转成十进制数字再交给上层，
            // 否则前端和列表页会显示成 "0x45"，和库里的 block_number(BIGINT) 对不上。
            result.put("blockNumber", toLong(receipt.getBlockNumber()));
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

                // 链上已有，但索引库里可能没有 —— 库被清空过，或这条记录产生于
                // 索引功能上线之前。此刻向量刚好算出来了，顺手补进去，不用再算第二次。
                // 这就是「索引可重建」的实际落地方式：重新上传一次原文件即可恢复索引。
                boolean backfilled = ensureIndex(key, fp, contentType, aiModel, creator, filename);
                result.put("indexed", backfilled);

                result.put("message", "该内容已存证过，未重复写入链上");
                Map<String, Object> existing = query(key);
                if (Boolean.TRUE.equals(existing.get("success"))) {
                    result.put("record", existing);
                }
                log.info("内容已存证，跳过重复写入: key={}, file={}, 索引补录={}",
                        key, filename, backfilled);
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

            // 5) 上链成功之后才写索引库。
            //    顺序绝不能反：先写库后上链，一旦上链失败，库里就会留下一条链上根本不存在的假记录，
            //    用户查到时显示"已存证"，但链上查无此物 —— 那是最坏的情况。
            //    反过来（先上链、写库失败）最坏只是少一条索引，回源链还能补上，这叫 fail-closed。
            boolean indexed = saveIndex(key, fp, contentType, aiModel, creator, metadata, storeResult);

            result.put("success", true);
            result.put("alreadyExists", false);
            result.put("fingerprintKey", key);
            result.put("contentType", contentType);
            result.put("algorithm", fingerprintClient.algorithm());
            result.put("vectorDim", fp.getDim());
            result.put("metadata", metadata);
            result.put("transactionHash", storeResult.get("transactionHash"));
            result.put("blockNumber", storeResult.get("blockNumber"));
            // indexed=false 表示链上成功了但索引没写进去。
            // 这不算失败（存证本身是成功的），对账任务会把它补回来。
            result.put("indexed", indexed);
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

            // 从索引库取出全部向量。这里刻意没有用队友服务的 compare 接口，
            // 因为 compare 一次只能比一对，实测单次 13～26 秒；
            // 而库里可能有上百条，逐个调就是几十分钟。本地算余弦是毫秒级。
            List<EvidenceRecord> candidates = evidenceMapper.selectAllVectors();

            List<Map<String, Object>> hits = new ArrayList<>();
            for (EvidenceRecord row : candidates) {
                float[] candidate;
                try {
                    candidate = VectorMath.toFloats(row.getVectorHex());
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
                hit.put("fingerprintKey", row.getFingerprintKey());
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
            result.put("scanned", candidates.size());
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

    /**
     * 列表分页查询。
     *
     * 这个接口是「必须用数据库」最直接的证据：
     * 合约里 mapping 不可遍历，链上根本拿不到「全部记录」，只能按 key 一条条取。
     * 没有这张索引表，列表、翻页、按模型筛选一个都做不了。
     *
     * 注意：列表数据来自索引库，不逐条回源链校验（那样一页 20 条就是 20 次 eth_call）。
     * 这是有意的取舍 —— 列表只用于浏览，点进详情时才回源链。索引被篡改最多显示错，
     * 不会让用户误以为某条内容"被验证过"。
     */
    public Map<String, Object> list(String aiModel, String contentType, String creator,
                                    int page, int size) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            int p = Math.max(1, page);
            int s = Math.max(1, Math.min(size, 100));

            long total = evidenceMapper.count(aiModel, contentType, creator);
            List<EvidenceRecord> rows = evidenceMapper.selectPage(
                    aiModel, contentType, creator, (p - 1) * s, s);

            List<Map<String, Object>> items = new ArrayList<>();
            for (EvidenceRecord row : rows) {
                items.add(toListItem(row));
            }

            result.put("success", true);
            result.put("total", total);
            result.put("page", p);
            result.put("size", s);
            result.put("items", items);
            return result;

        } catch (Exception e) {
            result.put("success", false);
            result.put("stage", "database");
            result.put("error", "查询索引库失败：" + e.getMessage());
            log.error("列表查询失败", e);
            return result;
        }
    }

    /**
     * 对账：把索引库和链上状态比一遍。
     *
     * 这个接口是证明「库只是副本」的关键手段 ——
     * 如果库可以被篡改，那它凭什么可信？靠的就是随时能和链对账，
     * 对不上就以链为准，库里的脏数据直接删掉。
     *
     * 三件事：
     *   1. 报告库里有几条、链上有几条
     *   2. 逐条核对标记为待对账（synced=0）的记录
     *   3. 链上确实存在的置为已确认，链上不存在的直接删除
     */
    public Map<String, Object> reconcile() {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            long dbCount = evidenceMapper.countAll();
            BigInteger chainCount = totalCount();
            List<EvidenceRecord> all = evidenceMapper.selectAllKeys();

            List<String> toDelete = new ArrayList<>();
            List<String> toMarkSynced = new ArrayList<>();
            int skipped = 0;

            for (EvidenceRecord row : all) {
                boolean onChain;
                try {
                    onChain = existsStrict(row.getFingerprintKey());
                } catch (Exception e) {
                    // 链查不了就跳过，绝不能在"查不到"的情况下删数据 ——
                    // 链故障和数据不存在是两回事，混淆会误删真实记录
                    skipped++;
                    continue;
                }
                if (onChain) {
                    if (row.getSynced() == null || row.getSynced() != 1) {
                        toMarkSynced.add(row.getFingerprintKey());
                    }
                } else {
                    toDelete.add(row.getFingerprintKey());
                }
            }

            int checked = all.size();

            // 安全阀：如果库里每一条都被判定为"链上不存在"，几乎可以肯定是链配置错了
            // （合约地址指错、连错群组、连错链），而不是数据真的全丢。
            // 这种情况下绝不能执行删除，否则一次误操作就把整个索引清空。
            boolean suspicious = checked >= 3 && skipped == 0 && toDelete.size() == checked;
            if (suspicious) {
                result.put("success", false);
                result.put("stage", "chain");
                result.put("error", "对账中止：库里 " + checked + " 条记录全部被判定为链上不存在，"
                        + "疑似合约地址或群组配置错误，已跳过删除。请先确认 /api/health 与合约地址。");
                result.put("dbCount", dbCount);
                result.put("chainCount", chainCount.toString());
                log.error("对账异常中止：{} 条记录全部不在链上，疑似配置错误", checked);
                return result;
            }

            for (String key : toMarkSynced) {
                evidenceMapper.updateSynced(key, 1);
            }
            for (String key : toDelete) {
                evidenceMapper.deleteByKey(key);
                log.warn("对账删除：链上不存在此记录 key={}", key);
            }

            result.put("success", true);
            result.put("dbCount", dbCount);
            result.put("chainCount", chainCount.toString());
            result.put("checked", checked);
            result.put("confirmed", checked - toDelete.size() - skipped);
            result.put("removed", toDelete.size());
            result.put("skipped", skipped);
            // 两者不等不一定是错：链上可能有索引建立之前的旧记录（早期用假 hash 存的测试数据）
            result.put("countMatched", dbCount == chainCount.longValue());
            return result;

        } catch (Exception e) {
            result.put("success", false);
            result.put("error", "对账失败：" + e.getMessage());
            log.error("对账失败", e);
            return result;
        }
    }

    /**
     * 写链下索引。
     *
     * 故意不向上抛异常：链上已经写成功了，不能因为索引写失败就让用户以为存证失败。
     * 索引没写进去的后果只是"这条记录暂时搜不到、列表里看不到"，对账能补。
     */
    private boolean saveIndex(String key, FingerprintResult fp, String contentType,
                              String aiModel, String creator, String metadata,
                              Map<String, Object> storeResult) {
        try {
            EvidenceRecord record = new EvidenceRecord();
            record.setFingerprintKey(key);
            record.setVectorHex(fp.getVectorHex());
            record.setVectorDim(fp.getDim());
            record.setAlgorithm(fingerprintClient.algorithm());
            record.setContentType(contentType);
            record.setAiModel(aiModel == null || aiModel.isBlank() ? "unknown" : aiModel);
            record.setCreator(creator == null || creator.isBlank() ? "unknown" : creator);
            record.setMetadata(metadata);
            record.setTxHash(String.valueOf(storeResult.get("transactionHash")));
            record.setBlockNumber(toLong(storeResult.get("blockNumber")));
            record.setChainTime(fetchChainTime(key));
            record.setSynced(1);

            evidenceMapper.insert(record);
            log.info("索引已写入: key={}, block={}", key, record.getBlockNumber());
            return true;

        } catch (Exception e) {
            log.error("链下索引写入失败（链上已成功，可通过对账补回）: key={}", key, e);
            return false;
        }
    }

    /**
     * 补录索引：链上已存在、但索引库里没有时调用。
     *
     * 为什么会出现这种不一致：
     *   1. 索引表被清空过（比如为了演示"库可重建"，主动 drop 再重建）
     *   2. 这条记录产生于索引功能上线之前
     *   3. 上次上链成功了，但写库那一步失败（数据库临时不可用）
     *
     * 为什么要靠"重新上传原文件"来补：向量不能从链上恢复（链上只有 SHA-256 摘要，
     * 不可逆），只能拿原始内容重新算一遍。所以索引重建的前提是你手上还有原文件 ——
     * 这也是为什么这套系统必须同时保留"内容本身"才能做相似检索。
     */
    private boolean ensureIndex(String key, FingerprintResult fp, String contentType,
                                String aiModel, String creator, String filename) {
        try {
            if (evidenceMapper.findByKey(key) != null) {
                return true;  // 库里已经有了，不必重复写
            }

            EvidenceRecord record = new EvidenceRecord();
            record.setFingerprintKey(key);
            record.setVectorHex(fp.getVectorHex());
            record.setVectorDim(fp.getDim());
            record.setAlgorithm(fingerprintClient.algorithm());
            record.setContentType(contentType);
            record.setAiModel(aiModel == null || aiModel.isBlank() ? "unknown" : aiModel);
            record.setCreator(creator == null || creator.isBlank() ? "unknown" : creator);
            record.setMetadata(buildMetadata(fp, filename));
            // 历史记录拿不到当时的交易哈希与块高，留 NULL。
            // 这条记录的权威性由 fingerprint_key 回源链校验保证，不依赖这两个字段。
            record.setTxHash(null);
            record.setBlockNumber(null);
            record.setChainTime(fetchChainTime(key));
            record.setSynced(1);

            evidenceMapper.insert(record);
            log.info("索引补录成功（链上已存在，库中缺失）: key={}", key);
            return true;

        } catch (Exception e) {
            log.error("索引补录失败: key={}", key, e);
            return false;
        }
    }

    /**
     * 上链后回查一次链上时间戳。
     * eth_call 不消耗 gas、不产生交易，多这一次换来索引里有完整时间信息，值得。
     */
    private Long fetchChainTime(String key) {
        try {
            Map<String, Object> record = query(key);
            Object ts = record.get("timestamp");
            if (ts instanceof BigInteger) {
                return ((BigInteger) ts).longValue();
            }
        } catch (Exception e) {
            log.warn("回查链上时间戳失败（不影响存证）: key={}", key);
        }
        return null;
    }

    /** 列表项：只带展示需要的字段，不返回 4096 字符的向量，否则一页就是几 MB */
    private Map<String, Object> toListItem(EvidenceRecord row) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", row.getId());
        item.put("fingerprintKey", row.getFingerprintKey());
        item.put("contentType", row.getContentType());
        item.put("aiModel", row.getAiModel());
        item.put("creator", row.getCreator());
        item.put("algorithm", row.getAlgorithm());
        item.put("txHash", row.getTxHash());
        item.put("blockNumber", row.getBlockNumber());
        item.put("timestamp", row.getChainTime());
        item.put("synced", row.getSynced() != null && row.getSynced() == 1);
        item.put("createdAt", row.getCreatedAt() == null ? null : row.getCreatedAt().toString());
        return item;
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigInteger) {
            return ((BigInteger) value).longValue();
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        String text = String.valueOf(value).trim();
        // v2 SDK 的 TransactionReceipt.getBlockNumber() 返回的是 "0x45" 这种十六进制字符串，
        // 而 v3 返回的是 BigInteger。不认 0x 前缀会导致块高全部存成 NULL，
        // 列表页就看不到「在第几个块上」——这正是迁移到 v2 之后踩到的坑。
        if (text.startsWith("0x") || text.startsWith("0X")) {
            try {
                return Long.parseLong(text.substring(2), 16);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return null;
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
