package com.aitrust.service.fingerprint;

import com.aitrust.dto.FingerprintResult;

/**
 * 指纹计算能力。
 *
 * 设计成接口而不是直接写一个类，原因有两个：
 *   1. 队友的服务地址、甚至算法都可能变，换实现时上层业务代码不用动；
 *   2. 将来要接本地兜底（服务器不可用时用感知哈希顶一下），也是加一个实现类而已。
 *
 * 但要注意：不同实现算出来的指纹语义不同，不能混用（详见 AiTrustProperties.Fingerprint 的注释）。
 */
public interface FingerprintClient {

    /**
     * 对一张图片或一段文本计算指纹。
     *
     * @param bytes    文件原始字节
     * @param filename 文件名，仅用于日志与返回回显
     * @return 指纹结果，绝不返回 null（失败时抛异常）
     * @throws FingerprintException 服务不可用、返回格式异常、维度不符等
     */
    FingerprintResult image(byte[] bytes, String filename);

    /** 当前实现的算法标识，会写进存证元数据里，用于说明「这条记录是用什么算的」 */
    String algorithm();
}
