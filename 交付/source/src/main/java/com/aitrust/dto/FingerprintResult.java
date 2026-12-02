package com.aitrust.dto;

/**
 * 一次指纹计算的结果。
 *
 * 对应队友服务的返回片段：
 * {
 *   "index": 1, "filename": "img14.jpg",
 *   "dim": 512, "norm": 1.0, "bytes": 2048,
 *   "vector_hex": "2c64493bcc5c103d..."   // 4096 个十六进制字符
 * }
 *
 * 关于 vectorHex 的长度，这点很关键：
 *   512 维 × 每维 4 字节（float32）= 2048 字节 = 4096 个十六进制字符。
 *   这串东西不能直接写进链上 —— 一笔交易的 input 要装 4KB 数据，gas 成本高，
 *   而且合约里的 string 操作很笨重。
 *   所以链上只存它的 SHA-256 摘要（64 个字符），原始向量存在链下库里。
 */
public class FingerprintResult {

    /** 512 维向量的十六进制表示，4096 个字符 */
    private String vectorHex;

    /** 维度，实测 512 */
    private int dim;

    /** 模长，实测 1.0（服务端已做 L2 归一化） */
    private double norm;

    /** 产生这个指纹的模型标识 */
    private String model;

    /** 模态：image / text */
    private String modality;

    /** 原始文件名，仅用于日志 */
    private String filename;

    public String getVectorHex() {
        return vectorHex;
    }

    public void setVectorHex(String vectorHex) {
        this.vectorHex = vectorHex;
    }

    public int getDim() {
        return dim;
    }

    public void setDim(int dim) {
        this.dim = dim;
    }

    public double getNorm() {
        return norm;
    }

    public void setNorm(double norm) {
        this.norm = norm;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getModality() {
        return modality;
    }

    public void setModality(String modality) {
        this.modality = modality;
    }

    public String getFilename() {
        return filename;
    }

    public void setFilename(String filename) {
        this.filename = filename;
    }
}
