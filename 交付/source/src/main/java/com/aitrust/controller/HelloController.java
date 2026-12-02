package com.aitrust.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 测试接口：验证后端能启动、能被访问。
 * @RestController 表示这是一个 HTTP 接口类，方法返回值直接变成 HTTP 响应。
 */
@RestController
public class HelloController {

    // 访问 http://localhost:8080/hello 会返回 "Hello, AI Trust!"
    @GetMapping("/hello")
    public String hello() {
        return "Hello, AI Trust!";
    }
}
