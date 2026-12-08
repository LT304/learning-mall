package com.example.mall;

import java.util.HashMap;
import java.util.Map;

public class ProductCachePractice {

    private final Map<String, Product> cache = new HashMap<>();
    private final Map<Long, Product> sampleProducts = Map.of(
            1L, new Product(1L, "机械键盘", 10),
            2L, new Product(2L, "无线鼠标", 5)
    );

    public static void main(String[] args) {
        ProductCachePractice practice = new ProductCachePractice();
        practice.showProduct(1L);
        practice.showProduct(1L);
        practice.showProduct(2L);
        practice.showProduct(999L);
    }

    private Product findById(long id) {
        // TODO（商品缓存）：替换下面的直接查询，写出先查缓存再查数据的流程。
        // 用 "product:detail:" + id 生成键。cache.get(key) 可以取得缓存里的商品。
        // 命中时打印“命中缓存”，直接返回。没命中时调用 queryProduct(id)。
        // 查到商品时调用 cache.put(key, product) 保存一份，最后返回查询结果。
        // 上次的练习草稿："product:detail:"cache.get(key);
        return queryProduct(id);
    }

    private Product queryProduct(long id) {
        // 用已知的示例数据模拟一次 MySQL 查询。
        System.out.println("模拟查询 MySQL，商品编号 " + id);
        return sampleProducts.get(id);
    }

    private void showProduct(long id) {
        Product product = findById(id);
        System.out.println(product == null ? "商品不存在" : product.getName());
    }
}
