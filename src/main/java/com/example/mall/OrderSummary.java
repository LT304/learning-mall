package com.example.mall;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OrderSummary(long orderId, BigDecimal totalAmount, LocalDateTime createdAt, String status) {
}
