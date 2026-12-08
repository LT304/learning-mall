package com.example.mall;

import java.math.BigDecimal;

// 保存商品数据，复习成员变量、构造方法和 getter。
public class Product {
    private long id;
    private String name;
    private int stock;
    private final BigDecimal price;
    private final boolean hasImage;

    public Product(long id, String name, int stock) {
        this(id, name, stock, null);
    }

    public Product(long id, String name, int stock, BigDecimal price) {
        this(id, name, stock, price, false);
    }

    public Product(long id, String name, int stock, BigDecimal price, boolean hasImage) {
        this.price = price;
        this.hasImage = hasImage;
        this.id = id;
        this.name = name;
        this.stock = stock;
    }

    // 框架通过公开 getter 读取数据，生成 JSON 响应。
    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getImageUrl() {
        return hasImage ? "/products/" + id + "/image" : null;
    }

    public int getStock() {
        return stock;
    }
}