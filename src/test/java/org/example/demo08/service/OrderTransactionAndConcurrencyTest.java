package org.example.demo08.service;

import org.example.demo08.common.BusinessException;
import org.example.demo08.dto.OrderCreateDTO;
import org.example.demo08.entity.Book;
import org.example.demo08.mapper.BookMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest // 启动完整 Spring 容器，连真实本地 MySQL study 库！
public class OrderTransactionAndConcurrencyTest {

    private final OrderService orderService;
    private final BookMapper bookMapper;
    private final JdbcTemplate jdbcTemplate; // 仅用于测试准备与清理脏数据

    @Autowired // 复习闪卡第2辑 #02：JUnit 5 测试类构造器必须显式加 @Autowired
    public OrderTransactionAndConcurrencyTest(OrderService orderService,
                                              BookMapper bookMapper,
                                              JdbcTemplate jdbcTemplate) {
        this.orderService = orderService;
        this.bookMapper = bookMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    // ==================== 实验①：真回滚验证 ====================
    @Test
    void whenInsertOrderFails_deductedStockMustRollback() {
        String testUser = "tx_user_" + UUID.randomUUID().toString().substring(0, 8);
        Long bookId = null;
        try {
            // 1. 准备真实测试用户 + 测试书（单价 99999，初始库存 2500）
            jdbcTemplate.update("INSERT INTO t_user (username, password) VALUES (?, ?)", testUser, "test_pwd");
            Book book = new Book();
            book.setTitle("事务回滚测试书");
            book.setAuthor("tester");
            book.setPrice(new BigDecimal("99999.00"));
            book.setStock(2500);
            bookMapper.insert(book);
            bookId = book.getId();

            // 2. 买 2000 本：
            //    ① deductStock 会真实成功执行（库存 2500 -> 500）
            //    ② totalAmount = 99999 * 2000 = 199,998,000 超出 t_order DECIMAL(10,2) 上限，
            //       导致 orderMapper.insert 在真实 MySQL 里直接报错！
            OrderCreateDTO dto = new OrderCreateDTO();
            dto.setBookId(bookId);
            dto.setQuantity(2000);

            assertThrows(Exception.class, () -> orderService.createOrder(testUser, dto));

            // 3. 查真实 MySQL：验证 @Transactional 把刚才扣掉的库存完好无损回滚回了 2500！
            Book afterBook = bookMapper.findById(bookId);
            Integer orderCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM t_order WHERE book_id = ?", Integer.class, bookId);

            System.out.println("====== 实验① 真回滚战报 ======");
            System.out.println("异常后真实库存 = " + afterBook.getStock() + "（预期 2500），真实订单数 = " + orderCount);
            assertEquals(2500, afterBook.getStock(), "库存必须回滚回 2500！");
            assertEquals(0, orderCount, "订单表绝不能有残留记录！");
        } finally {
            // 清理测试数据，绝不污染 study 库
            if (bookId != null) {
                jdbcTemplate.update("DELETE FROM t_order WHERE book_id = ?", bookId);
                jdbcTemplate.update("DELETE FROM book WHERE id = ?", bookId);
            }
            jdbcTemplate.update("DELETE FROM t_user WHERE username = ?", testUser);
        }
    }

    // ==================== 实验②：50 线程同一毫秒抢 10 本书（零超卖压测） ====================
    @Test
    void fiftyThreadsBuyTenBooks_zeroOversell() throws InterruptedException {
        String testUser = "race_user_" + UUID.randomUUID().toString().substring(0, 8);
        Long bookId = null;
        int totalThreads = 50;
        int initialStock = 10;
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);

        try {
            // 1. 准备真实测试用户 + 库存为 10 的热门书
            jdbcTemplate.update("INSERT INTO t_user (username, password) VALUES (?, ?)", testUser, "test_pwd");
            Book book = new Book();
            book.setTitle("高并发秒杀测试书");
            book.setAuthor("tester");
            book.setPrice(new BigDecimal("49.90"));
            book.setStock(initialStock);
            bookMapper.insert(book);
            bookId = book.getId();

            CountDownLatch startGun = new CountDownLatch(1);            // 起跑发令枪
            CountDownLatch doneLatch = new CountDownLatch(totalThreads); // 终点裁判
            AtomicInteger successCount = new AtomicInteger(0);
            AtomicInteger stockOutCount = new AtomicInteger(0);
            AtomicInteger otherErrorCount = new AtomicInteger(0);

            final Long targetBookId = bookId;
            for (int i = 0; i < totalThreads; i++) {
                pool.submit(() -> {
                    try {
                        startGun.await(); // 全员在起跑线憋着，等一声枪响！
                        OrderCreateDTO dto = new OrderCreateDTO();
                        dto.setBookId(targetBookId);
                        dto.setQuantity(1);
                        orderService.createOrder(testUser, dto);
                        successCount.incrementAndGet();
                    } catch (BusinessException e) {
                        stockOutCount.incrementAndGet(); // 预期：库存不足被原子行锁挡回
                    } catch (Exception e) {
                        e.printStackTrace();
                        otherErrorCount.incrementAndGet();
                    } finally {
                        doneLatch.countDown(); // 冲过终点报到
                    }
                });
            }

            // 2. 扣动发令枪！50 个线程同一毫秒齐冲 MySQL 行锁！
            startGun.countDown();
            doneLatch.await(); // 等全部 50 人跑完

            // 3. 查真实 MySQL 算总账
            Book afterBook = bookMapper.findById(bookId);
            Integer realOrders = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM t_order WHERE book_id = ?", Integer.class, bookId);

            System.out.println("====== 实验② 50 并发抢 10 本书战报 ======");
            System.out.println("抢购成功线程 = " + successCount.get()
                    + "，库存不足被拒 = " + stockOutCount.get()
                    + "，其他异常 = " + otherErrorCount.get()
                    + "，MySQL最终库存 = " + afterBook.getStock()
                    + "，MySQL真实订单数 = " + realOrders);

            assertEquals(0, otherErrorCount.get(), "不应出现非预期异常");
            assertEquals(initialStock, successCount.get(), "应恰好成功 10 人");
            assertEquals(totalThreads - initialStock, stockOutCount.get(), "应恰好 40 人因库存不足被拒");
            assertEquals(0, afterBook.getStock(), "最终库存必须精准归 0，绝不能为负！");
            assertEquals(initialStock, realOrders, "真实订单数必须恰好等于 10！");
        } finally {
            pool.shutdown();
            if (bookId != null) {
                jdbcTemplate.update("DELETE FROM t_order WHERE book_id = ?", bookId);
                jdbcTemplate.update("DELETE FROM book WHERE id = ?", bookId);
            }
            jdbcTemplate.update("DELETE FROM t_user WHERE username = ?", testUser);
        }
    }
}
