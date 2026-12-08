package com.example.mall;

import java.util.List;

// 分页响应中的四个字段，Spring 会把它们一起转成 JSON。
public record ProductPage(int page, int size, long total, List<Product> items) {
}
