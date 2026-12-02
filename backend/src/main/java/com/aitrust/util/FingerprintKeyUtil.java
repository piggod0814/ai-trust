package com.aitrust.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 指纹向量 → 链上键（fingerprint_key）的转换。
 *
 * 【为什么需要这一步】
 * 指纹服务返回的是一个 512 维 float32 向量，十六进制串长 4096 个字符。
 * 如果直接拿它当链上 key，会有三个问题：
 *   1. 交易体积大：一笔 store 交易的 input 里要塞 4KB 数据，gas 明显变高；
 *   2. 合约里 string 拼接、比较都很笨重，mapping 的 key 也太长；
 *   3. EVM 对单笔交易有体积上限，将来向量变长（比如换 CLIP-L 的 768 维）就可能越界。
 *
 * 所以采用「摘要上链、原像存库」：
 *   链上 key = SHA-256(向量原始字节)  → 恒定为 64 个十六进制字符
 *   完整向量 → 存链下库，用于相似度检索
 *
 * 【安全性说明（答辩会被问）】
 * SHA-256 是单向的，链上只有摘要，反推不出原向量，
 * 因此链上数据不会泄露「这张图长什么样」这类内容特征，只泄露「是否存在过」。
 * 但反过来，同一个文件算出的摘要必然相同，这是「查重」能力的基础。
 */
public final class FingerprintKeyUtil {

    private FingerprintKeyUtil() {
    }

    /**
     * 由指纹向量计算出链上使用的 key。
     *
     * @param vectorHex 指纹服务返回的十六进制向量串，长度必须为偶数
     * @return 64 个十六进制字符（SHA-256 摘要）
     */
    public static String fromVectorHex(String vectorHex) {
        if (vectorHex == null || vectorHex.isEmpty()) {
            throw new IllegalArgumentException("指纹向量为空，无法计算 fingerprint_key");
        }
        if (vectorHex.length() % 2 != 0) {
            throw new IllegalArgumentException(
                    "指纹向量长度非法（应为偶数个十六进制字符），实际长度=" + vectorHex.length());
        }
        return sha256Hex(hexToBytes(vectorHex));
    }

    /** 十六进制字符串 → 字节数组 */
    public static byte[] hexToBytes(String hex) {
        int len = hex.length();
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            int hi = Character.digit(hex.charAt(i), 16);
            int lo = Character.digit(hex.charAt(i + 1), 16);
            if (hi < 0 || lo < 0) {
                throw new IllegalArgumentException("指纹向量包含非十六进制字符，位置=" + i);
            }
            out[i / 2] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    /** 字节数组 → 小写十六进制字符串 */
    public static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    /** 计算 SHA-256，返回 64 个小写十六进制字符 */
    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return bytesToHex(md.digest(data));
        } catch (NoSuchAlgorithmException e) {
            // JDK 标准实现必然存在，理论上不会走到这里
            throw new IllegalStateException("当前 JDK 不支持 SHA-256", e);
        }
    }
}
