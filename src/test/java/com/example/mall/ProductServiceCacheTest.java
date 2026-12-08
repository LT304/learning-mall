package com.example.mall;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProductServiceCacheTest {

    // mock 创建可设定返回值的替身。ProductService 使用项目里的真实代码。
    private final ProductRepository repository = mock(ProductRepository.class);
    private final ProductDetailCache cache = mock(ProductDetailCache.class);
    private final RedisProductLock lock = mock(RedisProductLock.class);
    private final ProductService service = new ProductService(repository, cache, lock);

    @Test
    void returnsCachedProductWithoutQueryingDatabase() {
        long id = 1L;
        Product keyboard = new Product(id, "机械键盘", 10);
        when(cache.get(id)).thenReturn(new ProductDetailCache.Lookup(true, keyboard));

        Product result = service.findByIdWithRedisLock(id);

        assertNotNull(result);
        assertEquals(id, result.getId());
        assertEquals(10, result.getStock());
        verifyNoInteractions(repository, lock);
    }

    @Test
    void returnsNullWithoutQueryingDatabaseWhenMissingIsCached() {
        long id = 999L;
        when(cache.get(id)).thenReturn(new ProductDetailCache.Lookup(true, null));

        Product result = service.findByIdWithRedisLock(id);

        assertNull(result);
        verifyNoInteractions(repository, lock);
    }

    @Test

    void releasesLockWhenDatabaseQueryFails() {
        long id = 1L;
        // 两次查缓存都未命中，抢锁成功，随后查库抛出异常。
        when(cache.get(id)).thenReturn(new ProductDetailCache.Lookup(false, null));
        when(lock.tryAcquire(eq(id), anyString())).thenReturn(true);
        when(repository.findById(id)).thenThrow(new IllegalStateException("模拟查库失败"));

        // TODO 1：用 assertThrows 检查调用 service.findByIdWithRedisLock(id) 会抛出
        // IllegalStateException。第二个参数用 () -> 延迟这次调用。
assertThrows(IllegalStateException.class,()->service.findByIdWithRedisLock(id));
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(lock).tryAcquire(eq(id), token.capture());

        // TODO 2：用 verify 检查 lock.release 收到了同一个 id 和 token.getValue()。
verify(lock).release(id,token.getValue());
    }
}
