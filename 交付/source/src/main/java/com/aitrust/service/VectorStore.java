package com.aitrust.service;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 指纹向量的临时存放区。
 *
 * 【为什么必须存原始向量】
 * 链上只有 SHA-256 摘要（64 字符），摘要不可逆，反推不出向量。
 * 而"这张图和库里哪条记录最像"这个功能，必须拿两个原始向量算余弦相似度。
 * 所以向量本身必须留在链下 —— 这也是需求文档里"链下检索 + 链上验证"的分工来源。
 *
 * 【当前实现是临时的】
 * 用内存 Map 顶着，进程一重启数据就没了。它只够把演示链路跑通。
 * 正式版要换成数据库表 ai_evidence.vector_hex（建表语句见 数据库设计.md），
 * 届时把这里的 put/all 换成 Mapper 调用即可，接口保持不变。
 *
 * 【注意：内存版的内存占用】
 * 一条向量的 hex 串是 4096 个字符，Java 里约占 8KB。
 * 1000 条约 8MB，可以接受；1 万条就该换库了。
 */
@Component
public class VectorStore {

    private final Map<String, String> keyToVector = new ConcurrentHashMap<>();

    public void put(String fingerprintKey, String vectorHex) {
        if (fingerprintKey == null || vectorHex == null) {
            return;
        }
        keyToVector.put(fingerprintKey, vectorHex);
    }

    public String get(String fingerprintKey) {
        return keyToVector.get(fingerprintKey);
    }

    /** 只读视图，供相似度扫描使用 */
    public Map<String, String> all() {
        return Collections.unmodifiableMap(keyToVector);
    }

    public int size() {
        return keyToVector.size();
    }
}
