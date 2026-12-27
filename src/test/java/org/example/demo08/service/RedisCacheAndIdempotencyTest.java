package org.example.demo08.service;

import org.example.demo08.common.BusinessException;
import org.example.demo08.common.LoginUser;
import org.example.demo08.common.RedisKeys;
import org.example.demo08.common.TokenStore;
import org.example.demo08.dto.OrderCreateDTO;
import org.example.demo08.entity.Book;
import org.example.demo08.mapper.BookMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class RedisCacheAndIdempotencyTest {

    private final TokenStore tokenStore;
    private final BookService bookService;
    private final OrderService orderService;
    private final BookMapper bookMapper;
    private final StringRedisTemplate srt;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;

    @Autowired
    public RedisCacheAndIdempotencyTest(TokenStore tokenStore,
                                        BookService bookService,
                                        OrderService orderService,
                                        BookMapper bookMapper,
                                        StringRedisTemplate srt,
                                        ObjectMapper objectMapper,
                                        JdbcTemplate jdbcTemplate) {
        this.tokenStore = tokenStore;
        this.bookService = bookService;
        this.orderService = orderService;
        this.bookMapper = bookMapper;
        this.srt = srt;
        this.objectMapper = objectMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    // ==================== 实验⑤-A：Token 迁入真实 Redis（重启不丢 + 24h TTL） ====================
    @Test
    void tokenStore_persistsInRealRedisAndSurvivesNewInstance() {
        LoginUser loginUser = new LoginUser(777L, "redis_tester", "ADMIN");
        String token = tokenStore.create(loginUser);
        String key = RedisKeys.tokenKey(token);
        try {
            assertEquals(Boolean.TRUE, srt.hasKey(key), "真实 Redis 中必须存在 mall:token:{uuid}");
            Long ttlSec = srt.getExpire(key, TimeUnit.SECONDS);
            assertNotNull(ttlSec);
            assertTrue(ttlSec > 80000 && ttlSec <= 86400, "Token TTL 应约等于 24 小时，实际=" + ttlSec);

            // 模拟 JVM 重启：new 一个全新的 TokenStore，依然能从外部 Redis 查出登录身份！
            TokenStore restartedStore = new TokenStore(objectMapper, srt);
            LoginUser restored = restartedStore.getUser(token);
            assertNotNull(restored);
            assertEquals(777L, restored.getUserId());
            assertEquals("redis_tester", restored.getUsername());
            assertEquals("ADMIN", restored.getRole());

            restartedStore.remove(token);
            assertNull(restartedStore.getUser(token));
            assertEquals(Boolean.FALSE, srt.hasKey(key));
        } finally {
            srt.delete(key);
        }
    }

    // ==================== 实验⑤-B：图书详情旁路缓存 + 空值防穿透 + 写后删缓存 ====================
    @Test
    void bookDetailCacheAside_hitNullSentinelAndEvictOnWrite() {
        String testUser = "cache_user_" + UUID.randomUUID().toString().substring(0, 8);
        Long bookId = null;
        Long ghostId = -99999L;
        String ghostKey = RedisKeys.bookDetailKey(ghostId);
        try {
            jdbcTemplate.update("INSERT INTO t_user (username, password) VALUES (?, ?)", testUser, "test_pwd");
            Book book = new Book();
            book.setTitle("Redis旁路缓存实测书");
            book.setAuthor("tester");
            book.setPrice(new BigDecimal("68.00"));
            book.setStock(10);
            bookMapper.insert(book);
            bookId = book.getId();
            String bookKey = RedisKeys.bookDetailKey(bookId);

            // 1. 首次查详情 → 写回 Redis 且带随机抖动 TTL（30~35 分钟）
            Book first = bookService.getById(bookId);
            assertEquals("Redis旁路缓存实测书", first.getTitle());
            assertEquals(Boolean.TRUE, srt.hasKey(bookKey));
            Long ttlSec = srt.getExpire(bookKey, TimeUnit.SECONDS);
            assertNotNull(ttlSec);
            assertTrue(ttlSec >= 1750 && ttlSec <= 2100, "随机 TTL 应在 30~35 分钟内，实际=" + ttlSec);

            // 2. 查不存在的 ghostId → Redis 必须写入 60s "NULL" 防穿透哨兵
            BusinessException ex = assertThrows(BusinessException.class, () -> bookService.getById(ghostId));
            assertEquals(404, ex.getCode());
            assertEquals(RedisKeys.NULL_CACHE_VALUE, srt.opsForValue().get(ghostKey));
            Long nullTtl = srt.getExpire(ghostKey, TimeUnit.SECONDS);
            assertNotNull(nullTtl);
            assertTrue(nullTtl > 0 && nullTtl <= 60, "空值防穿透 TTL 应 <= 60s，实际=" + nullTtl);

            // 3. 修改图书 → 缓存必须被主动 DEL
            book.setPrice(new BigDecimal("88.00"));
            bookService.update(bookId, book);
            assertEquals(Boolean.FALSE, srt.hasKey(bookKey), "改书后必须删缓存！");

            // 4. 再查一次重新热起来，然后下单扣库存 → 缓存必须再次被 DEL
            Book reloaded = bookService.getById(bookId);
            assertEquals(0, new BigDecimal("88.00").compareTo(reloaded.getPrice()));
            assertEquals(Boolean.TRUE, srt.hasKey(bookKey));

            OrderCreateDTO dto = new OrderCreateDTO();
            dto.setBookId(bookId);
            dto.setQuantity(2);
            orderService.createOrder(testUser, dto, null);
            assertEquals(Boolean.FALSE, srt.hasKey(bookKey), "下单扣库存后必须删图书缓存！");
        } finally {
            srt.delete(ghostKey);
            if (bookId != null) {
                srt.delete(RedisKeys.bookDetailKey(bookId));
                jdbcTemplate.update("DELETE FROM t_order WHERE book_id = ?", bookId);
                jdbcTemplate.update("DELETE FROM book WHERE id = ?", bookId);
            }
            jdbcTemplate.update("DELETE FROM t_user WHERE username = ?", testUser);
        }
    }

    // ==================== 实验⑤-C：20 线程同毫秒携带同一 Idempotency-Key 狂点下单（只成 1 单！） ====================
    @Test
    void twentyThreadsSameIdempotencyKey_createsExactlyOneOrder() throws InterruptedException {
        String testUser = "idem_user_" + UUID.randomUUID().toString().substring(0, 8);
        String idemToken = "idem-" + UUID.randomUUID();
        Long bookId = null;
        Long userId = null;
        int totalThreads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        try {
            jdbcTemplate.update("INSERT INTO t_user (username, password) VALUES (?, ?)", testUser, "test_pwd");
            userId = jdbcTemplate.queryForObject("SELECT id FROM t_user WHERE username = ?", Long.class, testUser);

            Book book = new Book();
            book.setTitle("幂等防重并发压测书");
            book.setAuthor("tester");
            book.setPrice(new BigDecimal("45.00"));
            book.setStock(50);
            bookMapper.insert(book);
            bookId = book.getId();

            CountDownLatch startGun = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(totalThreads);
            AtomicInteger successCount = new AtomicInteger(0);
            AtomicInteger duplicateCount = new AtomicInteger(0);
            AtomicInteger otherErrorCount = new AtomicInteger(0);

            final Long targetBookId = bookId;
            for (int i = 0; i < totalThreads; i++) {
                pool.submit(() -> {
                    try {
                        startGun.await();
                        OrderCreateDTO dto = new OrderCreateDTO();
                        dto.setBookId(targetBookId);
                        dto.setQuantity(1);
                        orderService.createOrder(testUser, dto, idemToken);
                        successCount.incrementAndGet();
                    } catch (BusinessException e) {
                        if ("请勿重复提交订单".equals(e.getMessage())) {
                            duplicateCount.incrementAndGet();
                        } else {
                            otherErrorCount.incrementAndGet();
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                        otherErrorCount.incrementAndGet();
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            startGun.countDown();
            doneLatch.await();

            Book afterBook = bookMapper.findById(bookId);
            Integer realOrders = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM t_order WHERE book_id = ?", Integer.class, bookId);

            System.out.println("====== 实验⑤-C 20 线程同幂等键狂点下单战报 ======");
            System.out.println("成功成单 = " + successCount.get()
                    + "，Redis SET NX EX 拦截重复 = " + duplicateCount.get()
                    + "，其他异常 = " + otherErrorCount.get()
                    + "，MySQL 剩余库存 = " + afterBook.getStock()
                    + "（预期 49），真实订单数 = " + realOrders);

            assertEquals(0, otherErrorCount.get(), "不应出现非预期异常");
            assertEquals(1, successCount.get(), "同一 Idempotency-Key 只允许成 1 单！");
            assertEquals(totalThreads - 1, duplicateCount.get(), "其余 19 次重复提交必须被 Redis 拦回！");
            assertEquals(49, afterBook.getStock(), "库存只能扣 1 次！");
            assertEquals(1, realOrders, "MySQL 里只能有 1 笔订单！");
        } finally {
            pool.shutdown();
            if (userId != null) {
                srt.delete(RedisKeys.orderIdemKey(userId, idemToken));
            }
            if (bookId != null) {
                srt.delete(RedisKeys.bookDetailKey(bookId));
                jdbcTemplate.update("DELETE FROM t_order WHERE book_id = ?", bookId);
                jdbcTemplate.update("DELETE FROM book WHERE id = ?", bookId);
            }
            jdbcTemplate.update("DELETE FROM t_user WHERE username = ?", testUser);
        }
    }
}
