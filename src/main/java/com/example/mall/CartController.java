package com.example.mall;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
public class CartController {

    private final CartRepository cartRepository;
    private final CheckoutService checkoutService;

    public CartController(CartRepository cartRepository, CheckoutService checkoutService) {
        this.cartRepository = cartRepository;
        this.checkoutService = checkoutService;
    }

    @GetMapping("/cart/checkout-preview")
    public CheckoutPreview getCheckoutPreview(@SessionAttribute(name = UserController.LOGIN_USER, required = false)
                                               RegisteredUser user) {
        long userId = requireUserId(user);
        try {
            return checkoutService.preview(userId);
        } catch (CheckoutService.UnavailablePriceException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "购物车里有商品尚未设置有效价格");
        }
    }

    @GetMapping("/cart")
    public List<CartItem> getCart(@SessionAttribute(name = UserController.LOGIN_USER, required = false)
                                  RegisteredUser user) {
        return cartRepository.findByUserId(requireUserId(user));
    }

    @PostMapping("/cart/items")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addItem(@SessionAttribute(name = UserController.LOGIN_USER, required = false)
                        RegisteredUser user, @RequestBody AddCartItemRequest request) {
        long userId = requireUserId(user);
        Long productId = request.productId();
        Integer quantity = request.quantity();
        if (productId == null || productId <= 0 || quantity == null || quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入有效商品编号和正整数数量");
        }

        try {
            if (!cartRepository.addItem(userId, productId, quantity)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "商品不存在");
            }
        } catch (CartRepository.QuantityLimitExceededException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "购物车数量超过上限", error);
        }
    }

    @PutMapping("/cart/items/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateQuantity(@SessionAttribute(name = UserController.LOGIN_USER, required = false)
                               RegisteredUser user, @PathVariable("productId") long productId,
                               @RequestBody UpdateCartQuantityRequest request) {
        long userId = requireUserId(user);
        Integer quantity = request.quantity();
        if (productId <= 0 || quantity == null || quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入有效商品编号和正整数数量");
        }

        if (!cartRepository.updateQuantity(userId, productId, quantity)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "购物车里没有这件商品");
        }
    }

    @DeleteMapping("/cart/items/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeItem(@SessionAttribute(name = UserController.LOGIN_USER, required = false)
                           RegisteredUser user, @PathVariable("productId") long productId) {
        long userId = requireUserId(user);
        if (productId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入有效商品编号");
        }

        if (!cartRepository.removeItem(userId, productId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "购物车里没有这件商品");
        }
    }

    @DeleteMapping("/cart/items")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearCart(@SessionAttribute(name = UserController.LOGIN_USER, required = false)
                          RegisteredUser user) {
        cartRepository.clearByUserId(requireUserId(user));
    }

    private long requireUserId(RegisteredUser user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        return user.id();
    }
}
