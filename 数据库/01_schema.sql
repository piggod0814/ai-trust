-- ============================================================
--  ai-trust 链下索引库
--
--  这一步在整个系统里的位置：
--    链（FISCO BCOS）是唯一真相源，回答「这条内容是否真的存证过」
--    本库是链的派生副本，只回答「怎么快速找到它」
--
--  因此三条纪律：
--    1. 本表可以被随时清空重建（靠链上事件回放），不需要备份
--    2. 任何「查证」结论都必须回源链校验，不能只信本表
--    3. 写库一定在上链成功之后，顺序不能反（否则会产生链上不存在的假记录）
--
--  执行方式：
--    mysql -u root -p < 01_schema.sql
-- ============================================================

CREATE DATABASE IF NOT EXISTS ai_trust
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE ai_trust;

DROP TABLE IF EXISTS ai_evidence;

CREATE TABLE ai_evidence (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '自增主键',

    -- 链上主键。取 SHA-256(指纹向量原始字节)，恒为 64 位小写十六进制。
    -- 为什么不存 4096 字符的向量原文：链上 mapping 的 key 太长会显著推高 gas，
    -- 而且 EVM 对单笔交易体积有上限（换 768 维模型就会越界）。
    fingerprint_key CHAR(64)     NOT NULL COMMENT '链上主键：SHA-256(向量字节)',

    -- 相似检索必须用原始向量，SHA-256 不可逆，所以向量只能留在链下。
    -- 512 维 × 4 字节 = 2048 字节，转 hex 是 4096 字符，LONGTEXT 足够。
    vector_hex      LONGTEXT     NOT NULL COMMENT '向量原文，512维float32小端序hex',
    vector_dim      SMALLINT     NOT NULL DEFAULT 512 COMMENT '向量维度，用于换模型时识别',
    algorithm       VARCHAR(64)  NOT NULL COMMENT '算法标识，如 CLIP-ViT-B/32-512d',

    content_type    VARCHAR(16)  NOT NULL DEFAULT 'unknown' COMMENT 'image / video / audio / text',
    ai_model        VARCHAR(128) NOT NULL DEFAULT 'unknown' COMMENT '声明是哪个模型生成的（自报字段）',
    creator         VARCHAR(128) NOT NULL DEFAULT 'unknown' COMMENT '生成方标识（自报字段）',
    metadata        TEXT         COMMENT '链上元数据 JSON 原文，含 algo/dim/model/filename',

    -- 交易哈希与区块高度允许为空，是为了支持「历史记录补录」：
    -- 有些记录是先上链、后才有索引功能的，补录时拿不到当时的交易哈希。
    -- 这类记录的权威性由 fingerprint_key 回源链校验保证，不依赖这两个字段。
    tx_hash         CHAR(66)     NULL COMMENT '上链交易哈希；历史补录时未知，为 NULL',
    block_number    BIGINT       NULL COMMENT '所在区块高度；历史补录时未知，为 NULL',
    -- 注意：FISCO BCOS 的 block.timestamp 单位是毫秒，不是以太坊的秒。
    -- 链上实测值 1793149198508 对应 2026-10-28 08:59:58.508。
    chain_time      BIGINT       COMMENT '链上时间戳（毫秒）',

    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '写入本表的时间',

    -- 对账标记：1 = 已确认在链上存在；0 = 待核查（对账任务会把它补成 1）
    synced          TINYINT      NOT NULL DEFAULT 1 COMMENT '1=已确认 0=待对账',

    PRIMARY KEY (id),
    UNIQUE KEY uk_fingerprint_key (fingerprint_key),
    KEY idx_created_at (created_at),
    KEY idx_ai_model (ai_model),
    KEY idx_block_number (block_number)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COMMENT = '链下索引表：链的派生副本，可随时重建';
