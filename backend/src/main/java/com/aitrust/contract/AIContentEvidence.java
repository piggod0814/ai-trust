package com.aitrust.contract;

import org.fisco.bcos.sdk.abi.TypeReference;
import org.fisco.bcos.sdk.abi.datatypes.Bool;
import org.fisco.bcos.sdk.abi.datatypes.Function;
import org.fisco.bcos.sdk.abi.datatypes.Type;
import org.fisco.bcos.sdk.abi.datatypes.Utf8String;
import org.fisco.bcos.sdk.abi.datatypes.generated.Uint256;
import org.fisco.bcos.sdk.client.Client;
import org.fisco.bcos.sdk.contract.Contract;
import org.fisco.bcos.sdk.crypto.keypair.CryptoKeyPair;
import org.fisco.bcos.sdk.model.TransactionReceipt;
import org.fisco.bcos.sdk.transaction.model.exception.ContractException;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * AIContentEvidence 合约的 Java 包装类。
 *
 * 作用：把链上的 Solidity 合约，映射成 Java 里的方法，方便业务代码调用。
 * 你不用手动拼 ABI 编码，直接调用 store() / query() 即可。
 *
 * 原理：继承 SDK 的 Contract 抽象类，它内置了"编码器 + 发交易 + 拿回执"整套逻辑，
 * 我们只需要：
 *   - 写方法（store）→ executeTransaction(...) 发一笔上链交易
 *   - 读方法（query/exists）→ executeCallWithMultipleValueReturn(...) 做只读查询
 *
 * 【v2 SDK 迁移说明】
 * 本项目原用 FISCO BCOS Java SDK 3.8.0（org.fisco.bcos.sdk.v3.*）连 3.x 链。
 * 现改为 SDK 2.9.2（org.fisco.bcos.sdk.*）连 WeBASE 那套 2.11.0 链，原因：
 * WeBASE-Front 1.5.5 内置的是 SDK 2.9.3，只认 2.x 协议；后端要是还用 v3 SDK，
 * 两边连的不是同一个东西。迁移后包名去掉 .v3，ABI 编解码类从 codec.datatypes 回到 abi.datatypes。
 */
public class AIContentEvidence extends Contract {

    /** 合约二进制（部署用的字节码，调用已部署合约时用不到，但 Contract 构造要求传入） */
    public static final String CONTRACT_BINARY = "";

    /**
     * 构造合约包装类。
     *
     * 注意：合约地址不再写死在这里。它是「在某个群组里部署成功后」才产生的结果，
     * 换一条链就必须重新部署、重新填地址。所以地址从配置 ai-trust.contract.address 传入。
     *
     * @param client          已建立的链客户端
     * @param cryptoKeyPair   调用者私钥
     * @param contractAddress 已部署合约地址（0x 开头的 42 位十六进制）
     */
    public AIContentEvidence(Client client, CryptoKeyPair cryptoKeyPair, String contractAddress) {
        super(CONTRACT_BINARY, contractAddress, client, cryptoKeyPair);
    }

    /**
     * 存证：把一段内容的指纹 + 描述信息永久写进链。
     *
     * 对应 Solidity：function store(string contentHash, string contentType,
     *                 string aiModel, string creator, string metadata) returns(bool)
     *
     * @return 交易回执（含交易哈希、是否成功、触发的日志等）
     */
    public TransactionReceipt store(String contentHash, String contentType,
                                    String aiModel, String creator, String metadata)
            throws ContractException {
        // 构造一个函数调用描述：函数名 + 5 个入参 + 1 个返回值(bool)
        Function function = new Function(
                "store",
                Arrays.asList(
                        new Utf8String(contentHash),
                        new Utf8String(contentType),
                        new Utf8String(aiModel),
                        new Utf8String(creator),
                        new Utf8String(metadata)
                ),
                Collections.singletonList(new TypeReference<Bool>() {})
        );
        // 发一笔上链交易，等待回执
        return executeTransaction(function);
    }

    /**
     * 查证：凭指纹查回存证时的完整记录。
     *
     * 对应 Solidity：function query(string contentHash)
     *                 returns(string contentType, string aiModel, string creator,
     *                         string metadata, uint256 timestamp)
     *
     * @return 5 个返回值，顺序：内容类型、AI模型、生成者、元数据、时间戳
     */
    public List<Type> query(String contentHash) throws ContractException {
        Function function = new Function(
                "query",
                Collections.singletonList(new Utf8String(contentHash)),
                Arrays.asList(
                        new TypeReference<Utf8String>() {},
                        new TypeReference<Utf8String>() {},
                        new TypeReference<Utf8String>() {},
                        new TypeReference<Utf8String>() {},
                        new TypeReference<Uint256>() {}
                )
        );
        // 只读查询，不产生交易、不花 gas
        return executeCallWithMultipleValueReturn(function);
    }

    /**
     * 判断某个指纹是否已经存证过。
     *
     * 对应 Solidity：function exists(string contentHash) returns(bool)
     */
    public boolean exists(String contentHash) throws ContractException {
        Function function = new Function(
                "exists",
                Collections.singletonList(new Utf8String(contentHash)),
                Collections.singletonList(new TypeReference<Bool>() {})
        );
        List<Type> result = executeCallWithMultipleValueReturn(function);
        return ((Bool) result.get(0)).getValue();
    }

    /**
     * 查询链上一共存了多少条记录。
     *
     * 对应 Solidity：function totalCount() returns(uint256)
     */
    public BigInteger totalCount() throws ContractException {
        Function function = new Function(
                "totalCount",
                Collections.emptyList(),
                Collections.singletonList(new TypeReference<Uint256>() {})
        );
        List<Type> result = executeCallWithMultipleValueReturn(function);
        return (BigInteger) result.get(0).getValue();
    }
}
