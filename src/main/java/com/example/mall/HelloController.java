package com.example.mall;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// 将方法的返回值作为 HTTP 响应内容发送给客户端。
@RestController
public class HelloController {

    // 浏览器发送 GET /hello 请求时，执行下面的方法。
    @GetMapping("/hello")
    public String hello() {
        // 演示：这里返回的文字会由 Spring Boot 写入 HTTP 响应。
        return "我的商城后端启动了";
    }
}