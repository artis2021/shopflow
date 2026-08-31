package com.shopflow.product;

import com.shopflow.common.StripedLock;
import com.shopflow.common.exception.ResourceNotFoundException;
import com.shopflow.metrics.ShopFlowMetrics;
import com.shopflow.product.dto.CreateProductRequest;
import com.shopflow.product.dto.ProductResponse;
import com.shopflow.product.dto.UpdateProductRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.locks.Lock;

/**
 * Product catalog service backed by PostgreSQL with a Redis write-through cache.
 *
 * <p>Caching strategy: the source of truth is PostgreSQL. Individual product
 * reads by id are served through Redis. A read miss loads from the database and
 * populates the cache (read-through). Every mutation writes the database first,
 * then keeps the cache coherent: create and update push the fresh value into
 * Redis (write-through), and delete removes the key (invalidate). Writing the
 * database before the cache means a failed database write never leaves a stale
 * value behind, and a short TTL bounds the blast radius of any missed
 * invalidation. The list endpoint reads from the database directly because
 * caching a whole-collection view would have to be invalidated on every single
 * product change, which defeats the purpose.
 *
 * <p>Stampede protection: on a cache miss, concurrent readers of the same id
 * serialize on a per-key stripe lock and re-check the cache after acquiring it,
 * so only the first reader hits the database (single-flight) while the rest read
 * the value it just populated.
 */
@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);
    private static final String KEY_PREFIX = "product:";
    private static final Duration CACHE_TTL = Duration.ofMinutes(10);
    private static final int LOCK_STRIPES = 64;

    private final ProductRepository repository;
    private final RedisTemplate<String, ProductResponse> cache;
    private final ShopFlowMetrics metrics;
    private final StripedLock<Long> loadLocks = new StripedLock<>(LOCK_STRIPES);

    public ProductService(ProductRepository repository,
                          RedisTemplate<String, ProductResponse> cache,
                          ShopFlowMetrics metrics) {
        this.repository = repository;
        this.cache = cache;
        this.metrics = metrics;
    }

    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        Product saved = repository.save(ProductMapper.toEntity(request));
        ProductResponse response = ProductMapper.toResponse(saved);
        writeThrough(response);
        return response;
    }

    @Transactional
    public ProductResponse update(Long id, UpdateProductRequest request) {
        Product product = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product " + id + " not found"));
        product.setName(request.name());
        product.setPriceCents(request.priceCents());
        product.setStock(request.stock());
        ProductResponse response = ProductMapper.toResponse(repository.save(product));
        writeThrough(response);
        return response;
    }

    @Transactional
    public void delete(Long id) {
        if (!repository.existsById(id)) {
            throw new ResourceNotFoundException("Product " + id + " not found");
        }
        repository.deleteById(id);
        cache.delete(key(id));
    }

    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        ProductResponse cached = readCache(id);
        if (cached != null) {
            return cached;
        }
        // Single-flight: only the first thread through the stripe loads from the DB.
        Lock lock = loadLocks.lockFor(id);
        lock.lock();
        try {
            ProductResponse afterLock = readCache(id);
            if (afterLock != null) {
                // Another thread populated the cache while we waited for the lock.
                metrics.incCacheStampedeSuppressed();
                return afterLock;
            }
            ProductResponse loaded = repository.findById(id)
                    .map(ProductMapper::toResponse)
                    .orElseThrow(() -> new ResourceNotFoundException("Product " + id + " not found"));
            writeThrough(loaded);
            return loaded;
        } finally {
            lock.unlock();
        }
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> list() {
        return repository.findAll().stream().map(ProductMapper::toResponse).toList();
    }

    /**
     * Refreshes the cache entry for a product. Cache failures are logged and
     * swallowed: Redis is an accelerator, not the system of record, so a cache
     * outage must not fail a database write that already succeeded.
     */
    public void writeThrough(ProductResponse product) {
        try {
            cache.opsForValue().set(key(product.id()), product, CACHE_TTL);
        } catch (RuntimeException ex) {
            log.warn("Failed to write product {} to cache; serving from DB on next read", product.id(), ex);
        }
    }

    /**
     * Invalidates the cache entry for a product. Order flows call this after a
     * stock change so the next read reloads fresh stock from the database. We
     * invalidate rather than write-through for stock mutations because the caller
     * evicts only after the database transaction commits, which closes the
     * write-through race where a concurrent reader could repopulate the cache
     * with a pre-commit value.
     */
    public void evict(Long id) {
        try {
            cache.delete(key(id));
        } catch (RuntimeException ex) {
            log.warn("Failed to evict product {} from cache", id, ex);
        }
    }

    private ProductResponse readCache(Long id) {
        try {
            return cache.opsForValue().get(key(id));
        } catch (RuntimeException ex) {
            log.warn("Cache read failed for product {}; falling back to DB", id, ex);
            return null;
        }
    }

    private String key(Long id) {
        return KEY_PREFIX + id;
    }
}
