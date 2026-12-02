package com.aitrust.entity;

import java.time.LocalDateTime;

/**
 * 链下索引表 ai_evidence 的一行，对应一条链上存证记录的副本。
 *
 * 字段与表结构一一对应，MyBatis 通过 map-underscore-to-camel-case 自动把
 * fingerprint_key 映射到 fingerprintKey，不需要写 resultMap。
 *
 * 注意：这个对象是「链上记录的快照 + 检索用的向量」，不是权威数据。
 * 任何对外声称「已存证」的地方，都必须回源链校验 fingerprintKey 是否真的存在。
 */
public class EvidenceRecord {

    /** 自增主键 */
    private Long id;

    /** 链上主键：SHA-256(指纹向量字节)，64 位小写十六进制 */
    private String fingerprintKey;

    /** 向量原文，512 维 float32 小端序，4096 个十六进制字符 */
    private String vectorHex;

    /** 向量维度，换模型时用来自证 */
    private Integer vectorDim;

    /** 算法标识，如 CLIP-ViT-B/32-512d */
    private String algorithm;

    /** image / video / audio / text */
    private String contentType;

    /** 声明是哪个模型生成的（自报字段，不可信，仅展示） */
    private String aiModel;

    /** 生成方标识（自报字段） */
    private String creator;

    /** 链上元数据 JSON 原文 */
    private String metadata;

    /** 上链交易哈希 */
    private String txHash;

    /** 区块高度 */
    private Long blockNumber;

    /** 链上时间戳。FISCO BCOS 单位是毫秒，不是秒 */
    private Long chainTime;

    /** 写入本表的时间 */
    private LocalDateTime createdAt;

    /** 1=已确认在链上存在，0=待对账 */
    private Integer synced;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFingerprintKey() {
        return fingerprintKey;
    }

    public void setFingerprintKey(String fingerprintKey) {
        this.fingerprintKey = fingerprintKey;
    }

    public String getVectorHex() {
        return vectorHex;
    }

    public void setVectorHex(String vectorHex) {
        this.vectorHex = vectorHex;
    }

    public Integer getVectorDim() {
        return vectorDim;
    }

    public void setVectorDim(Integer vectorDim) {
        this.vectorDim = vectorDim;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public void setAlgorithm(String algorithm) {
        this.algorithm = algorithm;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public String getAiModel() {
        return aiModel;
    }

    public void setAiModel(String aiModel) {
        this.aiModel = aiModel;
    }

    public String getCreator() {
        return creator;
    }

    public void setCreator(String creator) {
        this.creator = creator;
    }

    public String getMetadata() {
        return metadata;
    }

    public void setMetadata(String metadata) {
        this.metadata = metadata;
    }

    public String getTxHash() {
        return txHash;
    }

    public void setTxHash(String txHash) {
        this.txHash = txHash;
    }

    public Long getBlockNumber() {
        return blockNumber;
    }

    public void setBlockNumber(Long blockNumber) {
        this.blockNumber = blockNumber;
    }

    public Long getChainTime() {
        return chainTime;
    }

    public void setChainTime(Long chainTime) {
        this.chainTime = chainTime;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public Integer getSynced() {
        return synced;
    }

    public void setSynced(Integer synced) {
        this.synced = synced;
    }
}
