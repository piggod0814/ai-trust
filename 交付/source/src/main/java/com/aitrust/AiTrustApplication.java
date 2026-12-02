package com.aitrust;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 程序入口：启动整个 SpringBoot 应用。
 * @SpringBootApplication 是一个组合注解，等于同时开启：
 *  - 自动配置（@EnableAutoConfiguration）
 *  - 组件扫描（@ComponentScan，自动找 @Controller/@Service 等）
 */
@SpringBootApplication
public class AiTrustApplication {

    public static void main(String[] args) {
        // 这一行就是"点火"：启动内嵌的 Tomcat，监听 8080 端口
        SpringApplication.run(AiTrustApplication.class, args);
    }
}
