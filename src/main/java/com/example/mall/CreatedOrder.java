package com.example.mall;

import java.math.BigDecimal;

public record CreatedOrder(long orderId, BigDecimal totalAmount) {
}
