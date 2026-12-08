package com.example.mall;

import java.math.BigDecimal;
import java.util.List;

public record CheckoutPreview(List<Item> items, BigDecimal totalAmount) {

    public record Item(long productId, String productName, BigDecimal unitPrice, int quantity) {
    }
}
