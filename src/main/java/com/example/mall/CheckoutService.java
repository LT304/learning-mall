package com.example.mall;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

@Service
public class CheckoutService {

    private static final BigDecimal MAX_ORDER_AMOUNT = new BigDecimal("99999999999999999.99");

    private final CartRepository cartRepository;
    private final OrderRepository orderRepository;
    private final ProductDetailCache productDetailCache;

    public CheckoutService(CartRepository cartRepository, OrderRepository orderRepository,
                           ProductDetailCache productDetailCache) {
        this.cartRepository = cartRepository;
        this.orderRepository = orderRepository;
        this.productDetailCache = productDetailCache;
    }

    public CreatedOrder placeOrder(long userId) {
        return placeOrder(userId, null, 0);
    }

    public CreatedOrder buyNow(long userId, long productId, int quantity) {
        return placeOrder(userId, productId, quantity);
    }

    private CreatedOrder placeOrder(long userId, Long productId, int quantity) {
        boolean fromCart = productId == null;
        List<CheckoutPreview.Item> items;
        CreatedOrder order;
        try (Connection connection = orderRepository.openConnection()) {
            connection.setAutoCommit(false);
            try {
                if (fromCart) {
                    items = cartRepository.findCheckoutItemsForUpdate(connection, userId);
                } else {
                    CheckoutPreview.Item item = orderRepository.findProductForPurchase(connection, productId, quantity);
                    if (item == null) {
                        throw new ProductNotFoundException();
                    }
                    items = List.of(item);
                }
                if (items.isEmpty()) {
                    throw new OrderRejectedException("购物车为空");
                }

                CheckoutPreview checkout = buildPreview(items);
                if (checkout.totalAmount().compareTo(MAX_ORDER_AMOUNT) > 0) {
                    throw new OrderRejectedException("订单金额超过上限");
                }

                for (CheckoutPreview.Item item : items) {
                    if (!orderRepository.deductStock(connection, item.productId(), item.quantity())) {
                        throw new OrderRejectedException("库存不足：" + item.productName());
                    }
                }

                order = orderRepository.create(connection, userId, checkout);
                if (fromCart) {
                    for (CheckoutPreview.Item item : items) {
                        if (!cartRepository.removeItem(connection, userId, item.productId())) {
                            throw new IllegalStateException("移除已结算商品失败");
                        }
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException error) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
                throw error;
            }
        } catch (SQLException error) {
            throw new IllegalStateException("下单失败", error);
        }

        for (CheckoutPreview.Item item : items) {
            productDetailCache.evict(item.productId());
        }

        return order;
    }

    public boolean cancelOrder(long userId, long orderId) {
        List<OrderDetail.Item> items = orderRepository.cancel(userId, orderId);
        if (items == null) {
            return false;
        }

        // cancel 返回明细时，订单状态和库存已经在 MySQL 提交。
        for (OrderDetail.Item item : items) {
            productDetailCache.evict(item.productId());
        }
        return true;
    }

    public CheckoutPreview preview(long userId) {
        return buildPreview(cartRepository.findCheckoutItems(userId));
    }

    private CheckoutPreview buildPreview(List<CheckoutPreview.Item> items) {
        for (CheckoutPreview.Item item : items) {
            if (item.unitPrice() == null || item.unitPrice().signum() < 0) {
                throw new UnavailablePriceException();
            }
        }
        return new CheckoutPreview(items, calculateTotal(items));
    }

    private BigDecimal calculateTotal(List<CheckoutPreview.Item> items) {

       BigDecimal Total =  new BigDecimal("0.00");
       for(CheckoutPreview.Item item: items){
           BigDecimal quantity = BigDecimal.valueOf(item.quantity());
           BigDecimal subtotal = item.unitPrice().multiply(quantity);
           Total = Total.add(subtotal);

        }
       return Total;
    }

    static final class OrderRejectedException extends RuntimeException {
        OrderRejectedException(String message) {
            super(message);
        }
    }

    static final class ProductNotFoundException extends RuntimeException {
    }

    static final class UnavailablePriceException extends RuntimeException {
    }
}
