package com.example.mall;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;

@RestController
public class ProductController {

    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

    // 成员变量：引用负责商品查询的服务对象。
    private final ProductService productService;
    private final AdminAccess adminAccess;

    public ProductController(ProductService productService, AdminAccess adminAccess) {
        this.productService = productService;
        this.adminAccess = adminAccess;
    }

    @GetMapping("/admin/products")
    public ArrayList<Product> listAdminProducts(
            @SessionAttribute(name = UserController.LOGIN_USER, required = false) RegisteredUser user) {
        adminAccess.requireAdmin(user);
        return productService.findAll();
    }

    @PutMapping("/admin/products/{id}/price")
    public Product updatePrice(@PathVariable("id") long id, @RequestBody UpdateProductPriceRequest request,
                               @SessionAttribute(name = UserController.LOGIN_USER, required = false)
                               RegisteredUser user) {
        adminAccess.requireAdmin(user);

        BigDecimal price = request.price();
        if (id <= 0 || !isValidPrice(price)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "单价须在 0 到 99999999.99 之间，最多两位小数");
        }

        Product product = productService.updatePrice(id, price);
        if (product == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "商品不存在");
        }
        return product;
    }

    @DeleteMapping("/admin/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProduct(@PathVariable("id") long id,
                              @SessionAttribute(name = UserController.LOGIN_USER, required = false)
                              RegisteredUser user) {
        adminAccess.requireAdmin(user);
        if (id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入有效商品编号");
        }

        try {
            if (!productService.deleteProduct(id)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "商品不存在");
            }
        } catch (ProductRepository.ProductInUseException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "商品已被购物车或订单引用，无法删除");
        }
    }

    @GetMapping(value = "/products", params = "!page")
    public ArrayList<Product> listProducts() {
        return productService.findAll();
    }

    @GetMapping(value = "/products", params = "page")
    public ArrayList<Product> listProductPage(@RequestParam("page") int page,
                                              @RequestParam(value = "size", defaultValue = "10") int size) {
        validatePagination(page, size);
        return productService.findPage(page, size);
    }

    @GetMapping("/products/page")
    public ProductPage getPageWithTotal(@RequestParam(value = "page", defaultValue = "1") int page,
                                        @RequestParam(value = "size", defaultValue = "10") int size) {
        validatePagination(page, size);
        return productService.findPageWithTotal(page, size);
    }

    private void validatePagination(int page, int size) {
        if (page < 1 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "页码至少为 1，每页数量须为 1 到 100");
        }
    }

    @GetMapping("/products/{id}")
    public Product getProduct(@PathVariable("id") long id,
                              @RequestParam(value = "cache", defaultValue = "") String cacheMode) {
        Product product;
        try {
            product = switch (cacheMode) {
                case "redis-lock" -> productService.findByIdWithRedisLock(id);
                case "redis" -> productService.findByIdWithCache(id);
                default -> productService.findById(id);
            };
        } catch (ProductService.CacheRebuildBusyException error) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "商品缓存正在重建，请稍后再试");

        }

        // 服务查不到商品时，由 Controller 返回 HTTP 404。
        if (product == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "商品不存在");
        }
        return product;
    }

    // 已接好的示例：Controller 接收关键词，交给 Service 查询，再返回结果。
    @GetMapping("/products/search")
    public ArrayList<Product> searchProducts(@RequestParam("keyword") String keyword) {
        return productService.search(keyword);
    }

    @PostMapping("/products/{id}/stock")
    public Product updateStock(@PathVariable("id") long id,
                               @RequestParam("stock") int stock,
                               @SessionAttribute(name = UserController.LOGIN_USER, required = false)
                               RegisteredUser user) {
        adminAccess.requireAdmin(user);
        if (id <= 0 || stock < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入有效商品编号和非负库存");
        }
        // 第一步：交给 Service 去改，拿回"改了几行"。
        int changed = productService.updateStock(id, stock);

        // 第二步：0 行表示数据库里没有这个商品，返回 404。
        if (changed == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "商品不存在");
        }

        // 第三步：改成功后，把数据库里最新的商品查出来返回。
        return productService.findById(id);
    }


    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public Product createProduct(@RequestBody CreateProductRequest request,
                                 @SessionAttribute(name = UserController.LOGIN_USER, required = false)
                                 RegisteredUser user) {
        adminAccess.requireAdmin(user);
        // Spring 把请求体中的 JSON 读成 request 对象。
        String name = request.getName();
        Integer stock = request.getStock();
        if (name == null || name.isBlank() || name.codePointCount(0, name.length()) > 100
                || stock == null || stock < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请填写商品名称和非负库存，名称最多 100 字");
        }

        BigDecimal price = request.getPrice();
        if (price != null && !isValidPrice(price)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "单价须在 0 到 99999999.99 之间，最多两位小数");
        }
        return productService.create(name, stock, price);
    }

    private boolean isValidPrice(BigDecimal price) {
        return price != null && price.signum() >= 0 && price.compareTo(MAX_PRICE) <= 0
                && price.stripTrailingZeros().scale() <= 2;
    }
}
