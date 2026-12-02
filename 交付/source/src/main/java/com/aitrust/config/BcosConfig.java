package com.aitrust.config;

import org.fisco.bcos.sdk.v3.config.ConfigOption;
import org.fisco.bcos.sdk.v3.config.exceptions.ConfigException;
import org.fisco.bcos.sdk.v3.config.model.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * FISCO BCOS 连链配置。
 *
 * 作用：把「链在哪、证书在哪」打包成 SDK 认识的 ConfigOption，供 BcosClientService 建立连接。
 *
 * 所有取值都来自 application.properties 的 ai-trust.chain.*，
 * 换一台机器/换一条链只需要改配置文件，不用改这个类。
 */
@Configuration
public class BcosConfig {

    private static final Logger log = LoggerFactory.getLogger(BcosConfig.class);

    private final AiTrustProperties properties;

    public BcosConfig(AiTrustProperties properties) {
        this.properties = properties;
    }

    @Bean
    public ConfigOption configOption() throws ConfigException {
        AiTrustProperties.Chain chain = properties.getChain();

        ConfigProperty property = new ConfigProperty();

        // ---------- 网络：节点地址 ----------
        List<String> peers = splitPeers(chain.getPeers());
        Map<String, Object> network = new HashMap<>();
        network.put("peers", peers);
        property.setNetwork(network);

        // ---------- 加密材料：证书 ----------
        Map<String, Object> cryptoMaterial = new HashMap<>();
        cryptoMaterial.put("certPath", chain.getCertPath());
        cryptoMaterial.put("useSMCrypto", String.valueOf(chain.isUseSmCrypto()));
        cryptoMaterial.put("disableSsl", "false");
        property.setCryptoMaterial(cryptoMaterial);

        // ---------- 账户 ----------
        Map<String, Object> account = new HashMap<>();
        account.put("keyStoreDir", chain.getKeyStoreDir());
        account.put("accountAddress", "");
        property.setAccount(account);

        // ---------- 线程池（留空用默认） ----------
        property.setThreadPool(new HashMap<>());

        log.info("链配置已加载: peers={}, group={}, certPath={}, sm={}",
                peers, chain.getGroup(), chain.getCertPath(), chain.isUseSmCrypto());

        return new ConfigOption(property);
    }

    /**
     * 把 "127.0.0.1:20200,127.0.0.1:20201" 拆成 List，同时去掉空格和空项。
     * 之所以要容错：队友从文档里复制配置，末尾很容易多一个逗号。
     */
    private List<String> splitPeers(String raw) {
        List<String> result = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            // 兜底给个默认值，避免起来就 NPE
            return new ArrayList<>(Arrays.asList("127.0.0.1:20200"));
        }
        for (String s : raw.split(",")) {
            String peer = s.trim();
            if (!peer.isEmpty()) {
                result.add(peer);
            }
        }
        return result;
    }
}
