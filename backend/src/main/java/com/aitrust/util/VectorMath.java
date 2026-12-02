package com.aitrust.util;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * 512 维浮点向量的运算。
 *
 * 【字节序为什么必须写死成小端】
 * 指纹服务由 Python 生成 hex：它是把 numpy 的 float32 数组按内存布局直接转成十六进制，
 * x86 平台上是小端序。Java 的 ByteBuffer 默认大端，如果照默认读，
 * 读出来的 512 个浮点数全部是乱码 —— 而且不会报错，只是余弦相似度算出来毫无意义。
 *
 * 这类错误极其隐蔽：程序能跑、有返回值、看起来"算出来了"，但结果是错的。
 * 验证办法：拿服务端 compare 返回的 similarity 做对照。
 * 我们把两个向量在本地算一遍，结果应该和它返回的数值一致（实测 0.796017）。
 */
public final class VectorMath {

    private VectorMath() {
    }

    /** 十六进制串 → 512 维浮点数组（小端序） */
    public static float[] toFloats(String vectorHex) {
        byte[] raw = FingerprintKeyUtil.hexToBytes(vectorHex);
        if (raw.length % 4 != 0) {
            throw new IllegalArgumentException(
                    "向量字节数不是 4 的倍数，无法按 float32 解析：" + raw.length);
        }
        FloatBuffer fb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
        float[] out = new float[fb.remaining()];
        fb.get(out);
        return out;
    }

    /**
     * 余弦相似度，取值范围 [-1, 1]，越接近 1 越相似。
     *
     * 服务端返回的向量已经做过 L2 归一化（norm=1.0），理论上直接点积就行。
     * 但这里仍然除以两个模长，原因是：
     * 万一将来服务端改了归一化策略，这里不会悄悄算错，而是照样算对。
     */
    public static double cosine(float[] a, float[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException(
                    "向量维度不一致：a=" + a.length + ", b=" + b.length);
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            normA += (double) a[i] * a[i];
            normB += (double) b[i] * b[i];
        }
        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    /** 便捷方法：直接由两个 hex 串算余弦相似度 */
    public static double cosineHex(String hexA, String hexB) {
        return cosine(toFloats(hexA), toFloats(hexB));
    }
}
