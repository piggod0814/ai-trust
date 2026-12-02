package com.aitrust.service;

import com.aitrust.config.AiTrustProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.fisco.bcos.sdk.BcosSDK;
import org.fisco.bcos.sdk.client.Client;
import org.fisco.bcos.sdk.config.ConfigOption;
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
 *
 * 【v2 SDK 迁移说明】
 * 1) 包名从 org.fisco.bcos.sdk.v3.* 变为 org.fisco.bcos.sdk.*
 * 2) BcosSDK.getClient(...) 在 v2 里收的是 Integer 群组号，不是 String。
 *    所以这里加了一个 parseGroupId()，把配置里的 "group0" / "group1" / "1" 统一转成 int。
 *    这个转换是必须的：v2 里群组是用数字标识的，传错群组不会报"群组不存在"，
 *    只会让你查到空数据 —— 那种错最难查，所以转换失败就直接抛，不给它静默的机会。
 * 3) getBlockNumber() 在 v2 返回 BigInteger，v3 也是，这行不用改。
 */
@Service
public class BcosClientService {

    private static final Logger log = LoggerFactory.getLogger(BcosClientService.class);

    private final ConfigOption configOption;
    private final AiTrustProperties properties;
    private BcosSDK bcosSDK;
    private Client client;
    private int groupId = -1;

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
            groupId = parseGroupId(group);
            bcosSDK = new BcosSDK(configOption);
            bcosSDK.checkGroupId(groupId);
            client = bcosSDK.getClient(groupId);
            log.info("FISCO SDK 初始化成功，已连接群组 {}（配置值 \"{}\"）", groupId, group);
        } catch (Exception e) {
            // 这里不抛异常是有意的：后端仍要能启动，让 /health 接口能把失败原因报出来。
            // 但如果节点没起，后面所有上链接口都会失败。
            log.error("FISCO SDK 初始化失败（群组配置 {}）—— 请确认节点已启动、证书与端口正确", group, e);
        }
    }

    /**
     * 把配置里的群组写法统一成 v2 SDK 要求的整数。
     *
     * 支持三种写法，因为历史文档和配置文件里出现过三种：
     *   "1"      → 1
     *   "group1" → 1
     *   "group0" → 0（老配置的默认值，注意它对应的其实是链上的 group1，见 application.properties 注释）
     *
     * 之所以要兼容 "group0"：v3 的群组从 0 开始编号，v2 从 1 开始。
     * 老配置写的 group0 在 v3 链上是第一个群组，迁到 v2 后第一个群组叫 1。
     * 这个映射只做一次，写在配置注释里，避免以后又踩。
     */
    private int parseGroupId(String raw) {
        if (raw == null || raw.isBlank()) {
            return 1;
        }
        String s = raw.trim().toLowerCase();
        if (s.startsWith("group")) {
            s = s.substring("group".length());
        }
        int id = Integer.parseInt(s);
        // v2 SDK 的群组号必须是 1 起的正整数；0 是 v3 的写法，这里转成 1
        return id == 0 ? 1 : id;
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

    /**
     * 当前实际连上的群组号（v2 是整数）。
     * 给对账、日志用，避免各处自己再解析一次配置。
     */
    public int getGroupId() {
        return groupId;
    }
}
