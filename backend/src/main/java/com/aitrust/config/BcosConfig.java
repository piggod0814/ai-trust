package com.aitrust.config;

import org.fisco.bcos.sdk.config.ConfigOption;
import org.fisco.bcos.sdk.config.exceptions.ConfigException;
import org.fisco.bcos.sdk.config.model.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
 *
 * 【v2 SDK 迁移说明】
 * 原用 org.fisco.bcos.sdk.v3.config.*（SDK 3.8.0 连 3.x 链）；
 * 现改为 org.fisco.bcos.sdk.config.*（SDK 2.9.2 连 WeBASE 的 2.11.0 链）。
 * 内部 Map 的 key 名不变（peers / certPath / useSMCrypto / keyStoreDir）。
 *
 * 【v2 的一个重要差异：证书必须落在真实目录里】
 * v3 的 SDK 用 ClassPathResource 读证书，放进 jar 里也能读；
 * v2 的 ConfigProperty 是拿 certPath 当「文件系统路径」拼的（conf\ca.crt），
 * 它读不到 fat jar 内部（BOOT-INF/classes/conf/...）。
 * 所以这里做了兜底：先把证书目录解析成一个真实存在的目录，
 * 如果磁盘上没有，就从 classpath 里抽出来写到临时目录，再把路径交给 SDK。
 */
@Configuration
public class BcosConfig {

    private static final Logger log = LoggerFactory.getLogger(BcosConfig.class);

    /** certPath 下 v2 SDK 必须存在的三个文件 */
    private static final String[] CERT_FILES = {"ca.crt", "sdk.crt", "sdk.key"};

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
        cryptoMaterial.put("certPath", resolveCertPath(chain.getCertPath()));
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
                peers, chain.getGroup(), cryptoMaterial.get("certPath"), chain.isUseSmCrypto());

        return new ConfigOption(property);
    }

    /**
     * 把 certPath 解析成一个「真实存在且三个证书齐全」的目录。
     *
     * 依次尝试：
     *   1) 用户配的路径本身（相对路径按当前工作目录算）——开发时是 backend/conf
     *   2) 机器上已知的 v2 链证书目录（WSL 的 webase-front/conf 映射不到，所以这里只兜底临时目录）
     *   3) 从 classpath 的 conf/ 把三个证书抽到 java.io.tmpdir/ai-trust-conf
     *
     * 之所以要这一层：v2 SDK 只认文件系统路径，打成的 fat jar 里读不到证书。
     */
    private String resolveCertPath(String configured) {
        // 1) 直接用配置值
        Path direct = Path.of(configured);
        if (allPresent(direct)) {
            log.info("证书目录可用: {}", direct.toAbsolutePath());
            return configured;
        }

        // 2) 从 classpath 抽到临时目录
        try {
            Path tmp = Path.of(System.getProperty("java.io.tmpdir"), "ai-trust-conf");
            Files.createDirectories(tmp);
            boolean extractedAny = false;
            for (String name : CERT_FILES) {
                ClassPathResource resource = new ClassPathResource("conf/" + name);
                if (!resource.exists()) {
                    continue;
                }
                Path target = tmp.resolve(name);
                try (InputStream in = resource.getInputStream()) {
                    Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                }
                extractedAny = true;
            }
            if (extractedAny && allPresent(tmp)) {
                log.info("证书已从 classpath 释放到临时目录: {}", tmp.toAbsolutePath());
                return tmp.toAbsolutePath().toString();
            }
            log.error("classpath 里的证书不完整，找不到 conf/ca.crt、conf/sdk.crt、conf/sdk.key");
        } catch (IOException e) {
            log.error("释放证书到临时目录失败: {}", e.getMessage());
        }

        // 3) 全都失败也要把配置返回去，让 SDK 自己报「证书缺失」，错误信息比 NPE 好查
        log.warn("证书目录仍不可用，返回配置原值 {}，SDK 会在连链时报证书缺失", configured);
        return configured;
    }

    /** 目录里三个证书是否都在且非空 */
    private boolean allPresent(Path dir) {
        for (String name : CERT_FILES) {
            Path f = dir.resolve(name);
            if (!Files.isRegularFile(f)) {
                return false;
            }
            try {
                if (Files.size(f) == 0) {
                    return false;
                }
            } catch (IOException e) {
                return false;
            }
        }
        return true;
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
