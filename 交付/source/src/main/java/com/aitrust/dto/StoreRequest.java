package com.aitrust.dto;

/**
 * 存证请求 DTO。
 *
 * 前端调用 POST /evidence/store 时，请求体 JSON 会映射成这个对象。
 * 示例 JSON：
 * {
 *   "contentHash": "0940120808219058",
 *   "contentType": "image",
 *   "aiModel": "StableDiffusion-v2",
 *   "creator": "platform_A",
 *   "metadata": "{\"width\":1024,\"height\":1024}"
 * }
 */
public class StoreRequest {

    /** 内容指纹（pHash / simhash 等算出来的那串） */
    private String contentHash;

    /** 内容类型：image / text / video 等 */
    private String contentType;

    /** AI 模型名 */
    private String aiModel;

    /** 生成者 / 平台标识 */
    private String creator;

    /** 额外元数据（JSON 字符串，可放尺寸、时长、说明等） */
    private String metadata;

    public String getContentHash() {
        return contentHash;
    }

    public void setContentHash(String contentHash) {
        this.contentHash = contentHash;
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
}
