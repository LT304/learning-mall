package com.example.mall;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.UUID;


// 告诉 Spring：创建并管理这个商品服务对象，供 Controller 使用。
@Service
public class ProductService {

    // 成员变量：引用负责数据库查询的 Repository 对象。
    private final ProductRepository productRepository;
    private final ProductDetailCache productDetailCache;
    private final RedisProductLock redisProductLock;
    private final Object[] cacheMissLocks = new Object[32];

    public ProductService(ProductRepository productRepository, ProductDetailCache productDetailCache,
                          RedisProductLock redisProductLock) {
        this.productRepository = productRepository;
        this.productDetailCache = productDetailCache;
        this.redisProductLock = redisProductLock;
        for (int i = 0; i < cacheMissLocks.length; i++) {
            cacheMissLocks[i] = new Object();
        }
    }

    // 服务层不再自己造数据，而是把查询交给 Repository 去数据库里查。
    public Product findById(long id) {
        return productRepository.findById(id);
    }

    public Product findByIdWithCache(long id) {
        ProductDetailCache.Lookup cached = productDetailCache.get(id);
        if (cached.hit()) {
            return cached.product();
        }

        // 同一商品编号总是选中同一个锁对象。
        int lockIndex = Math.floorMod(id, cacheMissLocks.length);
        synchronized (cacheMissLocks[lockIndex]) {
            // TODO（热门商品）：拿到锁后，再调用一次 productDetailCache.get(id)。
            // 用新的 Lookup 判断是否命中。命中时直接返回它的 product()。
            // 想一想，命中 MISSING 时，product() 的值是什么？

ProductDetailCache.Lookup rechecked =  productDetailCache.get(id);
if(rechecked.hit()){
    return rechecked.product();

}
            return loadAndCacheProduct(id);
        }
    }

    public Product findByIdWithRedisLock(long id) {
        String token = UUID.randomUUID().toString();
        for (int attempt = 0; attempt < 8; attempt++) {
            ProductDetailCache.Lookup cached = productDetailCache.get(id);
            if (cached.hit()) {
                return cached.product();
            }

            boolean acquired;
            try {
                acquired = redisProductLock.tryAcquire(id, token);
            } catch (DataAccessException error) {
                // Redis 连接异常时，用本机已有的缓存查询流程降级。
                return findByIdWithCache(id);
            }
            if (acquired) {
                return rebuildWithRedisLock(id, token);
            }

            if (attempt < 7) {
                try {
                    Thread.sleep(40);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    throw new CacheRebuildBusyException();
                }
            }
        }
        throw new CacheRebuildBusyException();
    }

    private Product rebuildWithRedisLock(long id, String token) {
        try {
            ProductDetailCache.Lookup rechecked = productDetailCache.get(id);

            if (rechecked.hit()) {
                return rechecked.product();
            }
            // TODO（持锁回填）：替换下一行。先用 findById(id) 查询 MySQL，
            // 再将编号、查询结果和本次 token 交给 productDetailCache.putIfOwner。
            // 查不到商品时也把 null 传给该方法，最后返回查询结果。
            Product product = findById(id);
            productDetailCache.putIfOwner(id,product,token);
            return product;
        } finally {
            redisProductLock.release(id, token);
        }

    }

    private Product loadAndCacheProduct(long id) {
        Product product = findById(id);
        if (product != null) {
            productDetailCache.put(product);
        } else {
            productDetailCache.putMissing(id);
        }
        return product;
    }

    static final class CacheRebuildBusyException extends RuntimeException {
    }

    public ArrayList<Product> search(String keyword) {
        return productRepository.search(keyword);
    }

    // 练习 2 已完成：修改库存的业务方法。
    // Service 里不写 SQL，只把活儿转交给 Repository —— 这就是分层。
    // 返回值是"实际改动的行数"：1 表示改成功，0 表示库里没有这个商品。
    public int updateStock(long id, int stock) {
        int changed = productRepository.updateStock(id, stock);
        // TODO（库存修改后删除缓存）：如果 changed 大于 0，删除这件商品的详情缓存。
        // 缓存对象是 productDetailCache，删除方法是 evict(long id)。
     if(changed>0){
         productDetailCache.evict(id);

     }
        return changed;
    }


    public Product updatePrice(long id, BigDecimal price) {
        int changed = productRepository.updatePrice(id, price);
        if (changed > 0) {
            productDetailCache.evict(id);
        }
        return findById(id);
    }

    public boolean deleteProduct(long id) {
        if (productRepository.deleteById(id) == 0) {
            return false;
        }
        productDetailCache.evict(id);
        return true;
    }

    public ArrayList<Product> findAll() {
        return productRepository.findAll();
    }

    public ArrayList<Product> findPage(int page, int size) {
        return productRepository.findPage(page, size);
    }

    public ProductPage findPageWithTotal(int page, int size) {
        return productRepository.findPageWithTotal(page, size);
    }

    ProductRepository.ProductImage findImage(long id) {
        return productRepository.findImage(id);
    }

    boolean saveImage(long id, ProductRepository.ProductImage image) {
        if (!productRepository.saveImage(id, image)) {
            return false;
        }
        productDetailCache.evict(id);
        return true;
    }

    public Product create(String name, int stock, BigDecimal price) {
        Product product = productRepository.insert(name, stock, price);
        // 新商品入库后删除这个编号之前可能留下的空结果缓存。
        productDetailCache.evict(product.getId());
        return product;
    }
}
