// SPDX-License-Identifier: Apache-2.0
pragma solidity >=0.4.24 <=0.8.11;

// ============================================================
// AI内容可信标识存证合约
// 作用：AI平台生成内容时，把内容的指纹(pHash)和元数据打包存到链上，
//      之后任何人都能凭指纹查询「这段内容是否AI生成、由谁生成」。
// ============================================================
contract AIContentEvidence {

    // ------------------------------------------------------------
    // 第1部分：数据结构 —— 定义一个"存证记录"长什么样
    // ------------------------------------------------------------

    // 一条存证记录包含哪些信息
    struct Evidence {
        string contentHash;   // 内容指纹(pHash)，唯一标识一段内容
        string contentType;   // 内容类型：image / text / video / audio
        string aiModel;       // 生成这段内容的AI模型名，如 "GPT-4" "StableDiffusion"
        string creator;       // 生成者/平台标识
        string metadata;      // 附加元数据(JSON字符串)，如尺寸、参数、描述等
        uint256 timestamp;    // 上链时间戳
    }

    // 核心：存证登记表。用指纹查记录。
    // mapping 可以理解成"字典"：key → value
    // 这里 key = contentHash(指纹)，value = Evidence(整条记录)
    mapping(string => Evidence) private records;

    // 已存证的总条数
    uint256 public totalCount;

    // ------------------------------------------------------------
    // 第2部分：事件 —— 每次存证后广播一条日志，方便外部监听
    // ------------------------------------------------------------
    event EvidenceStored(
        string contentHash,
        string aiModel,
        uint256 timestamp
    );

    // ------------------------------------------------------------
    // 第3部分：函数 —— 合约对外提供的操作
    // ------------------------------------------------------------

    // 存证：把一段内容登记上链
    function store(
        string memory contentHash,
        string memory contentType,
        string memory aiModel,
        string memory creator,
        string memory metadata
    ) public returns (bool) {
        // 校验：指纹不能为空
        require(bytes(contentHash).length > 0, "contentHash empty");

        // 校验：同一指纹不能重复存证（一个内容只登记一次）
        require(bytes(records[contentHash].contentHash).length == 0,
                "evidence already exists");

        // 写入登记表
        records[contentHash] = Evidence({
            contentHash: contentHash,
            contentType: contentType,
            aiModel: aiModel,
            creator: creator,
            metadata: metadata,
            timestamp: block.timestamp   // 当前区块时间
        });

        totalCount++;

        // 广播事件
        emit EvidenceStored(contentHash, aiModel, block.timestamp);

        return true;
    }

    // 查证：凭指纹查这段内容是否已登记、由谁生成
    function query(string memory contentHash)
        public
        view
        returns (
            string memory contentType,
            string memory aiModel,
            string memory creator,
            string memory metadata,
            uint256 timestamp
        )
    {
        Evidence storage e = records[contentHash];

        // 若指纹对应的记录不存在，contentHash 字段为空
        require(bytes(e.contentHash).length > 0, "evidence not found");

        return (e.contentType, e.aiModel, e.creator, e.metadata, e.timestamp);
    }

    // 快速判断：这段内容是否已存证（返回 true/false）
    function exists(string memory contentHash) public view returns (bool) {
        return bytes(records[contentHash].contentHash).length > 0;
    }
}
