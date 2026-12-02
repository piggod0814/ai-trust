package com.aitrust.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 本项目所有「跟环境相关」的配置，统一从 application.properties 的 ai-trust.* 读取。
 *
 * 为什么要做这一层：链地址、证书位置、群组名、合约地址，这几样东西在开发机和
 * 演示机上是完全不同的。如果写死在 Java 代码里，换一台机器就得改代码、重新编译。
 * 抽成配置后，队友只需要改 application.properties 这一个文件。
 *
 * 对应配置示例：
 *   ai-trust.chain.peers=127.0.0.1:20200
 *   ai-trust.chain.group=group1
 *   ai-trust.chain.cert-path=conf
 *   ai-trust.chain.use-sm-crypto=false
 *   ai-trust.contract.address=0x...
 */
@Component
@ConfigurationProperties(prefix = "ai-trust")
public class AiTrustProperties {

    /** 链连接相关 */
    private Chain chain = new Chain();

    /** 合约相关 */
    private Contract contract = new Contract();

    /** 指纹服务相关 */
    private Fingerprint fingerprint = new Fingerprint();

    public Chain getChain() {
        return chain;
    }

    public void setChain(Chain chain) {
        this.chain = chain;
    }

    public Contract getContract() {
        return contract;
    }

    public void setContract(Contract contract) {
        this.contract = contract;
    }

    public Fingerprint getFingerprint() {
        return fingerprint;
    }

    public void setFingerprint(Fingerprint fingerprint) {
        this.fingerprint = fingerprint;
    }

    public static class Chain {

        /** 节点地址，多个用英文逗号分隔，例如 127.0.0.1:20200,127.0.0.1:20201 */
        private String peers = "127.0.0.1:20200";

        /**
         * 群组名。v2（2.x）的群组从 1 开始编号，第一个群组就是 "group1"；
         * v3 是从 0 开始，所以老配置里写的是 "group0"。
         * BcosClientService.parseGroupId() 两种写法都认，"group0" 也会被解释成 1。
         */
        private String group = "group1";

        /**
         * 证书目录。
         * - 写相对名（如 conf）：从 classpath 下找，即 src/main/resources/conf/
         * - 写绝对路径（如 /home/xx/fisco/sdk/conf）：直接用该目录
         * 三个文件必须有：ca.crt、sdk.crt、sdk.key
         */
        private String certPath = "conf";

        /** 是否国密。用标准 RSA 证书就填 false */
        private boolean useSmCrypto = false;

        /** 私钥存储目录（SDK 自动生成账户时用） */
        private String keyStoreDir = "account";

        public String getPeers() {
            return peers;
        }

        public void setPeers(String peers) {
            this.peers = peers;
        }

        public String getGroup() {
            return group;
        }

        public void setGroup(String group) {
            this.group = group;
        }

        public String getCertPath() {
            return certPath;
        }

        public void setCertPath(String certPath) {
            this.certPath = certPath;
        }

        public boolean isUseSmCrypto() {
            return useSmCrypto;
        }

        public void setUseSmCrypto(boolean useSmCrypto) {
            this.useSmCrypto = useSmCrypto;
        }

        public String getKeyStoreDir() {
            return keyStoreDir;
        }

        public void setKeyStoreDir(String keyStoreDir) {
            this.keyStoreDir = keyStoreDir;
        }
    }

    public static class Contract {

        /**
         * 已部署合约的地址。
         * 注意：这个地址是「在某个群组里部署后」才产生的，换一条链就必须重新部署并改这里。
         * 留空时启动不会报错，但调用存证/查证接口会明确提示「合约地址未配置」。
         */
        private String address = "";

        public String getAddress() {
            return address;
        }

        public void setAddress(String address) {
            this.address = address;
        }
    }

    /**
     * 指纹服务（队友张程昊的 FastAPI 服务）。
     *
     * 该服务只做一件事：图片/文本 → 指纹向量，或者在传入两个文件时直接返回相似度。
     * 实测返回：CLIP ViT-B/32 的 512 维 float32 向量，转成 hex 字符串是 4096 个字符。
     *
     * 为什么这一层必须做成配置：
     *   开发时队友的服务挂在内网穿透地址上（每次重启域名会变），
     *   演示时在他本机直连 127.0.0.1:8000。
     *   这两种情况只改配置文件，不用动代码。
     */
    public static class Fingerprint {

        /**
         * 服务模式。
         *   remote = 调用队友的 FastAPI 服务（当前唯一可用实现）
         *   local  = 本机兜底（尚未实现，留作后续）
         *
         * 注意：两种模式算出的指纹语义完全不同（CLIP 向量 vs 感知哈希），
         * 一旦混用，同一个文件会算出不同指纹，存证记录就对不上了。
         * 所以切换模式等于换了一套指纹体系，历史数据无法互相查证。
         */
        private String mode = "remote";

        /** 服务地址，不带结尾斜杠。例：http://127.0.0.1:8000 */
        private String baseUrl = "http://127.0.0.1:8000";

        /** 统一入口路径 */
        private String path = "/api/fingerprint";

        /** 建连超时（毫秒） */
        private int connectTimeout = 8000;

        /**
         * 读超时（毫秒）。
         * 实测：经内网穿透、且模型首次加载时，单次调用要 18～26 秒。
         * 设为 120 秒是为了给「冷启动 + 大图」留足余量，否则演示时会莫名超时。
         */
        private int readTimeout = 120000;

        /** CLIP 向量维度，用于校验返回结果是否符合预期 */
        private int expectedDim = 512;

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }

        public int getConnectTimeout() {
            return connectTimeout;
        }

        public void setConnectTimeout(int connectTimeout) {
            this.connectTimeout = connectTimeout;
        }

        public int getReadTimeout() {
            return readTimeout;
        }

        public void setReadTimeout(int readTimeout) {
            this.readTimeout = readTimeout;
        }

        public int getExpectedDim() {
            return expectedDim;
        }

        public void setExpectedDim(int expectedDim) {
            this.expectedDim = expectedDim;
        }
    }
}
