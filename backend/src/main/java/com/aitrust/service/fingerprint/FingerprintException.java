package com.aitrust.service.fingerprint;

/**
 * 指纹计算失败。
 *
 * 单独定义而不是直接抛 RuntimeException，是为了让上层能区分：
 *   「指纹服务挂了」（可提示用户稍后重试）
 *   「上链失败」（可提示联系管理员）
 * 这两种故障在演示现场的处理方式完全不同，混在一起就没法给出准确提示。
 */
public class FingerprintException extends RuntimeException {

    public FingerprintException(String message) {
        super(message);
    }

    public FingerprintException(String message, Throwable cause) {
        super(message, cause);
    }
}
