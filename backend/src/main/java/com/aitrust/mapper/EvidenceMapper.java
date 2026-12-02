package com.aitrust.mapper;

import com.aitrust.entity.EvidenceRecord;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 链下索引表 ai_evidence 的访问接口。
 *
 * 用注解写 SQL 而不是 XML，因为这个表只有 6 个操作，XML 反而增加文件跳转成本。
 * 将来 SQL 复杂起来（多表 join、复杂动态条件）再拆 XML 也不迟。
 */
@Mapper
public interface EvidenceMapper {

    /**
     * 写入一条索引。
     *
     * 用 ON DUPLICATE KEY UPDATE 而不是先查后插：
     * 两个请求同时上传同一个文件时，先查后插会有一个撞唯一键报错；
     * 这样写是幂等的，重复执行不报错也不产生第二条。
     *
     * 注意这里故意不更新业务字段（id = id 是空操作）：
     * 已存证的内容不应该被后来的请求改写元数据，否则等于允许覆盖存证信息。
     */
    @Insert("INSERT INTO ai_evidence "
            + "(fingerprint_key, vector_hex, vector_dim, algorithm, content_type, ai_model, creator, "
            + " metadata, tx_hash, block_number, chain_time, synced) "
            + "VALUES (#{fingerprintKey}, #{vectorHex}, #{vectorDim}, #{algorithm}, #{contentType}, "
            + " #{aiModel}, #{creator}, #{metadata}, #{txHash}, #{blockNumber}, #{chainTime}, #{synced}) "
            + "ON DUPLICATE KEY UPDATE id = id")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(EvidenceRecord record);

    /** 按链上主键查一条 */
    @Select("SELECT * FROM ai_evidence WHERE fingerprint_key = #{fingerprintKey}")
    EvidenceRecord findByKey(@Param("fingerprintKey") String fingerprintKey);

    /**
     * 取出全部向量，供相似检索遍历。
     *
     * 只取三列，不取 metadata/tx_hash 等：
     * 一条向量 hex 就有 4096 个字符，多取一个字段就多几十 MB 的传输。
     *
     * 这是当前实现的性能瓶颈（全表扫描 + 内存里算余弦）。
     * 数据量到万级时应改成向量索引（如 LSH 分桶、或者用 MySQL 8 的向量检索插件）。
     */
    @Select("SELECT fingerprint_key, vector_hex, vector_dim FROM ai_evidence")
    List<EvidenceRecord> selectAllVectors();

    /** 分页查询的筛选条件复用，避免 count 和 list 两处 SQL 不一致 */
    String WHERE_CLAUSE =
            "<where>"
                    + "<if test=\"aiModel != null and aiModel != ''\"> AND ai_model = #{aiModel}</if>"
                    + "<if test=\"contentType != null and contentType != ''\"> AND content_type = #{contentType}</if>"
                    + "<if test=\"creator != null and creator != ''\"> AND creator = #{creator}</if>"
                    + "</where>";

    /**
     * 列表分页。
     *
     * 为什么这个接口必须靠数据库：合约里 mapping 不可遍历，
     * 拿不到「全部存证记录」，只能按 key 一条条取。
     * 没有这张表，就没法做列表、翻页、按模型筛选。
     */
    @Select("<script>"
            + "SELECT id, fingerprint_key, vector_dim, algorithm, content_type, ai_model, creator, "
            + "       metadata, tx_hash, block_number, chain_time, created_at, synced "
            + "FROM ai_evidence "
            + WHERE_CLAUSE
            + " ORDER BY id DESC LIMIT #{size} OFFSET #{offset}"
            + "</script>")
    List<EvidenceRecord> selectPage(@Param("aiModel") String aiModel,
                                    @Param("contentType") String contentType,
                                    @Param("creator") String creator,
                                    @Param("offset") int offset,
                                    @Param("size") int size);

    /** 列表总数，筛选条件与 selectPage 完全一致 */
    @Select("<script>"
            + "SELECT COUNT(*) FROM ai_evidence "
            + WHERE_CLAUSE
            + "</script>")
    long count(@Param("aiModel") String aiModel,
               @Param("contentType") String contentType,
               @Param("creator") String creator);

    /** 本表总条数（不做筛选），用于和链上 totalCount 对账 */
    @Select("SELECT COUNT(*) FROM ai_evidence")
    long countAll();

    /** 查出所有待对账的记录（synced=0） */
    @Select("SELECT id, fingerprint_key, tx_hash, block_number, synced FROM ai_evidence WHERE synced = 0")
    List<EvidenceRecord> selectUnsynced();

    /**
     * 只取主键，供全量对账使用。
     *
     * 不返回 vector_hex：一条 4096 字符，一万条就是 40 MB，
     * 而对账根本用不到向量，只需要 key 去链上问一句"你在不在"。
     */
    @Select("SELECT id, fingerprint_key, synced FROM ai_evidence ORDER BY id")
    List<EvidenceRecord> selectAllKeys();

    /** 更新对账状态 */
    @Update("UPDATE ai_evidence SET synced = #{synced} WHERE fingerprint_key = #{fingerprintKey}")
    int updateSynced(@Param("fingerprintKey") String fingerprintKey, @Param("synced") int synced);

    /** 删除一条（对账时发现链上不存在，说明这条是脏数据） */
    @Update("DELETE FROM ai_evidence WHERE fingerprint_key = #{fingerprintKey}")
    int deleteByKey(@Param("fingerprintKey") String fingerprintKey);
}
