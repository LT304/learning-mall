package com.example.mall;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CheckoutServiceTest {

    @Test
    void rollsBackWhenSecondProductIsOutOfStock() throws SQLException {
        long userId = 42L;
        var keyboard = new CheckoutPreview.Item(1L, "机械键盘", new BigDecimal("199.90"), 2);
        var mouse = new CheckoutPreview.Item(2L, "无线鼠标", new BigDecimal("79.90"), 1);

        var connection = mock(Connection.class);
        var cartRepository = mock(CartRepository.class);
        var orderRepository = mock(OrderRepository.class);
        var cache = mock(ProductDetailCache.class);
        var checkout = new CheckoutService(cartRepository, orderRepository, cache);

        when(orderRepository.openConnection()).thenReturn(connection);
        when(cartRepository.findCheckoutItemsForUpdate(connection, userId)).thenReturn(List.of(keyboard, mouse));
        when(orderRepository.deductStock(connection, keyboard.productId(), keyboard.quantity())).thenReturn(true);
        when(orderRepository.deductStock(connection, mouse.productId(), mouse.quantity())).thenReturn(false);

        // TODO 1 检查 checkout.placeOrder(userId) 抛出 CheckoutService.OrderRejectedException。
        // 用 assertThrows 和上一题练过的 () -> 写法。
assertThrows(CheckoutService.OrderRejectedException.class,()->checkout.placeOrder(userId));

        verify(orderRepository).deductStock(connection, keyboard.productId(), keyboard.quantity());
        verify(orderRepository).deductStock(connection, mouse.productId(), mouse.quantity());

        // TODO 2 用 verify 检查 connection.rollback() 执行了一次，并用 never() 检查 commit() 从未执行。

verify(connection).rollback();
verify(connection,never()).commit();
        verifyNoInteractions(cache);
    }
}
