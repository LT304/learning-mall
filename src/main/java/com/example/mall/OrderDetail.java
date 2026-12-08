package com.example.mall;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderDetail(long orderId, BigDecimal totalAmount, LocalDateTime createdAt, String status, List<Item> items) {

    public record Item(long productId, String productName, BigDecimal unitPrice, int quantity) {
    }
}
