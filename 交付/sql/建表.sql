-- ============================================================
--  ai-trust 链下派生索引表
--
--  说明：当前版本的后端（v1.0.0）尚未接入持久层，这张表先建好备用，
--        等下一版加了 MyBatis 的 Mapper 和 Service 后才会真正读写它。
--
--  定位：链是权威账本，这张表只是「派生索引」，随时可能是错的，
--        所以查证接口一定会回源链上比对。即使把这张表整个删掉，
--        也能靠扫 EvidenceStored 事件完整重建。
-- ============================================================

CREATE DATABASE IF NOT EXISTS ai_trust
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

USE ai_trust;

DROP TABLE IF EXISTS evidence_index;

CREATE TABLE evidence_index (
  id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '自增主键，仅库内使用',
  fingerprint_key  CHAR(64)        NOT NULL COMMENT 'SHA-256(指纹字节) 的十六进制，即链上 contentHash',
  fingerprint      VARCHAR(512)    NOT NULL COMMENT '指纹原文（64 位 01 串 或 512 维向量 JSON），供链下近似比对',
  modality         VARCHAR(16)     NOT NULL COMMENT 'image / text / audio / video',
  ai_model         VARCHAR(128)    DEFAULT NULL COMMENT 'AI 模型名，链上数据的副本',
  creator          VARCHAR(128)    DEFAULT NULL COMMENT '生成方标识，链上数据的副本',
  metadata         TEXT            COMMENT '链上 metadata 的副本，以链上返回值为准',
  tx_hash          CHAR(66)        NOT NULL COMMENT '上链交易哈希 0x + 64',
  block_number     BIGINT UNSIGNED NOT NULL COMMENT '所在区块高度',
  chain_ts         BIGINT UNSIGNED NOT NULL COMMENT '链上 block.timestamp（秒）',
  synced_at        DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '写入本库的时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_fp (fingerprint_key),
  UNIQUE KEY uk_tx (tx_hash),
  KEY idx_model (ai_model),
  KEY idx_ts (chain_ts),
  KEY idx_modality (modality)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='存证记录的链下派生索引';
