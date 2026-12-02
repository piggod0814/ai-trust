package com.aitrust.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 跨域配置。
 *
 * 为什么需要：前端开发服务器跑在 http://localhost:5173，后端在 8080。
 * 浏览器同源策略认为「端口不同 = 不同源」，会拦掉响应（注意：请求其实已经到后端了，
 * 后端日志里看不到任何错误，只有浏览器控制台报 CORS policy）。
 *
 * 这里放行所有来源，仅供开发与演示使用。若将来部署到公网，务必收窄成具体域名。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                // 用 allowedOriginPatterns 而不是 allowedOrigins：
                // 开 allowCredentials(true) 时 Spring 禁止配 "*"，会直接启动失败
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
