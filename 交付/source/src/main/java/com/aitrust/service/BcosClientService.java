package com.aitrust.service;

import com.aitrust.config.AiTrustProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.fisco.bcos.sdk.v3.BcosSDK;
import org.fisco.bcos.sdk.v3.client.Client;
import org.fisco.bcos.sdk.v3.config.ConfigOption;
import org.fisco.bcos.sdk.v3.model.TransactionReceipt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 区块链连接服务：负责"建立/关闭与链的连接"，并提供最基本的链操作。
 *
 * 这是后端的"链底座"，后续所有存证、查证都会通过它来调合约。
 *
 * 生命周期：
 *  - @PostConstruct：Spring 启动时自动建连接
 *  - @PreDestroy：Spring 关闭时自动断开连接
 */
@Service
public class BcosClientService {

    private static final Logger log = LoggerFactory.getLogger(BcosClientService.class);

    private final ConfigOption configOption;
    private final AiTrustProperties properties;
    private BcosSDK bcosSDK;
    private Client client;

    public BcosClientService(ConfigOption configOption, AiTrustProperties properties) {
        this.configOption = configOption;
        this.properties = properties;
    }

    /**
     * 启动时建立连接。
     * build 方法会根据配置去连链；拿到的 client 就是后续所有操作的入口。
     */
    @PostConstruct
    public void init() {
        String group = properties.getChain().getGroup();
        try {
            bcosSDK = new BcosSDK(configOption);
            client = bcosSDK.getClient(group);
            log.info("FISCO SDK 初始化成功，已连接群组 {}", group);
        } catch (Exception e) {
            // 这里不抛异常是有意的：后端仍要能启动，让 /health 接口能把失败原因报出来。
            // 但如果节点没起，后面所有上链接口都会失败。
            log.error("FISCO SDK 初始化失败（群组 {}）—— 请确认节点已启动、证书与端口正确", group, e);
        }
    }

    /**
     * 关闭时释放连接。
     */
    @PreDestroy
    public void destroy() {
        if (bcosSDK != null) {
            bcosSDK.stopAll();
        }
    }

    /**
     * 读当前区块高度（连链验证就用它）。
     */
    public long getBlockNumber() {
        return client.getBlockNumber().getBlockNumber().longValue();
    }

    /**
     * 判断链是否连上（能读到区块高度就算连上）。
     */
    public boolean isConnected() {
        try {
            getBlockNumber();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public Client getClient() {
        return client;
    }
}
