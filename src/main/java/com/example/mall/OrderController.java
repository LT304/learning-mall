package com.example.mall;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
public class OrderController {

    private final CheckoutService checkoutService;
    private final OrderRepository orderRepository;

    public OrderController(CheckoutService checkoutService, OrderRepository orderRepository) {
        this.checkoutService = checkoutService;
        this.orderRepository = orderRepository;
    }

    @GetMapping("/orders")
    public List<OrderSummary> listOrders(@SessionAttribute(name = UserController.LOGIN_USER, required = false)
                                         RegisteredUser user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        return orderRepository.findByUserId(user.id());
    }

    @GetMapping("/orders/{orderId}")
    public OrderDetail getOrderDetail(@PathVariable("orderId") long orderId,
                                      @SessionAttribute(name = UserController.LOGIN_USER, required = false)
                                      RegisteredUser user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        if (orderId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入有效订单编号");
        }

        OrderDetail order = orderRepository.findDetail(user.id(), orderId);
        if (order == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "订单不存在");
        }
        return order;
    }

    @PostMapping("/orders/{orderId}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelOrder(@PathVariable("orderId") long orderId,
                            @SessionAttribute(name = UserController.LOGIN_USER, required = false)
                            RegisteredUser user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        if (orderId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入有效订单编号");
        }
        try {
            if (!checkoutService.cancelOrder(user.id(), orderId)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "订单不存在");
            }
        } catch (OrderRepository.CancellationRejectedException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, error.getMessage());
        }
    }

    @PostMapping("/orders/buy-now")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedOrder buyNow(@SessionAttribute(name = UserController.LOGIN_USER, required = false)
                               RegisteredUser user, @RequestBody BuyNowRequest request) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        Long productId = request.productId();
        Integer quantity = request.quantity();
        if (productId == null || productId <= 0 || quantity == null || quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入有效商品编号和正整数数量");
        }

        try {
            return checkoutService.buyNow(user.id(), productId, quantity);
        } catch (CheckoutService.ProductNotFoundException error) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "商品不存在");
        } catch (CheckoutService.UnavailablePriceException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "商品尚未设置有效价格");
        } catch (CheckoutService.OrderRejectedException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, error.getMessage());
        }
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedOrder placeOrder(@SessionAttribute(name = UserController.LOGIN_USER, required = false)
                                   RegisteredUser user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }

        try {
            return checkoutService.placeOrder(user.id());
        } catch (CheckoutService.UnavailablePriceException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "购物车里有商品尚未设置有效价格");
        } catch (CheckoutService.OrderRejectedException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, error.getMessage());
        }
    }
}
