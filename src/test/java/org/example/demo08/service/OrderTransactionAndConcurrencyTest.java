package org.example.demo08.service;

import org.example.demo08.common.BusinessException;
import org.example.demo08.common.PageResult;
import org.example.demo08.dto.AdminBookQuery;
import org.example.demo08.dto.AdminOrderQuery;
import org.example.demo08.dto.OrderCreateDTO;
import org.example.demo08.entity.Book;
import org.example.demo08.entity.Order;
import org.example.demo08.mapper.BookMapper;
import org.example.demo08.vo.AdminOrderVO;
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
    private final BookService bookService;
    private final BookMapper bookMapper;
    private final JdbcTemplate jdbcTemplate; // 仅用于测试准备与清理脏数据

    @Autowired // 复习闪卡第2辑 #02：JUnit 5 测试类构造器必须显式加 @Autowired
    public OrderTransactionAndConcurrencyTest(OrderService orderService,
                                              BookService bookService,
                                              BookMapper bookMapper,
                                              JdbcTemplate jdbcTemplate) {
        this.orderService = orderService;
        this.bookService = bookService;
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

            assertThrows(Exception.class, () -> orderService.createOrder(testUser, dto, null));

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
                        orderService.createOrder(testUser, dto, null);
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

    // ==================== 实验③：50 线程同一毫秒狂点取消同一笔订单（防双倍回补库存） ====================
    @Test
    void fiftyThreadsCancelSameOrder_restoreStockExactlyOnce() throws InterruptedException {
        String testUser = "cancel_user_" + UUID.randomUUID().toString().substring(0, 8);
        Long bookId = null;
        int totalThreads = 50;
        int initialStock = 10;
        int buyQty = 3;
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);

        try {
            // 1. 准备测试用户 + 库存 10 的图书，并正常下单买 3 本（库存降为 7）
            jdbcTemplate.update("INSERT INTO t_user (username, password) VALUES (?, ?)", testUser, "test_pwd");
            Book book = new Book();
            book.setTitle("并发取消防刷库存测试书");
            book.setAuthor("tester");
            book.setPrice(new BigDecimal("39.90"));
            book.setStock(initialStock);
            bookMapper.insert(book);
            bookId = book.getId();

            OrderCreateDTO dto = new OrderCreateDTO();
            dto.setBookId(bookId);
            dto.setQuantity(buyQty);
            Order order = orderService.createOrder(testUser, dto, null);
            assertEquals(initialStock - buyQty, bookMapper.findById(bookId).getStock());

            CountDownLatch startGun = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(totalThreads);
            AtomicInteger successCount = new AtomicInteger(0);
            AtomicInteger rejectedCount = new AtomicInteger(0);
            AtomicInteger otherErrorCount = new AtomicInteger(0);

            final Long orderId = order.getId();
            for (int i = 0; i < totalThreads; i++) {
                pool.submit(() -> {
                    try {
                        startGun.await();
                        orderService.cancelOrder(testUser, orderId);
                        successCount.incrementAndGet();
                    } catch (BusinessException e) {
                        rejectedCount.incrementAndGet();
                    } catch (Exception e) {
                        e.printStackTrace();
                        otherErrorCount.incrementAndGet();
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            // 2. 发令枪响：50 个线程同一毫秒齐冲 cancelOrderAtomic 行锁！
            startGun.countDown();
            doneLatch.await();

            // 3. 查真实 MySQL 验账：必须只成功 1 次、库存精确回到 10（绝不翻倍）
            Book afterBook = bookMapper.findById(bookId);
            String finalStatus = jdbcTemplate.queryForObject(
                    "SELECT status FROM t_order WHERE id = ?", String.class, orderId);

            System.out.println("====== 实验③ 50 并发取消同一订单战报 ======");
            System.out.println("取消成功线程 = " + successCount.get()
                    + "，被拒线程 = " + rejectedCount.get()
                    + "，其他异常 = " + otherErrorCount.get()
                    + "，MySQL最终库存 = " + afterBook.getStock()
                    + "（预期 " + initialStock + "），订单状态 = " + finalStatus);

            assertEquals(0, otherErrorCount.get(), "不应出现非预期异常");
            assertEquals(1, successCount.get(), "同一笔订单只允许取消成功 1 次");
            assertEquals(totalThreads - 1, rejectedCount.get(), "其余 49 个并发线程必须被原子条件更新挡回");
            assertEquals(initialStock, afterBook.getStock(), "库存必须精确回补 1 次回到 10，绝不能刷爆！");
            assertEquals("CANCELLED", finalStatus);
        } finally {
            pool.shutdown();
            if (bookId != null) {
                jdbcTemplate.update("DELETE FROM t_order WHERE book_id = ?", bookId);
                jdbcTemplate.update("DELETE FROM book WHERE id = ?", bookId);
            }
            jdbcTemplate.update("DELETE FROM t_user WHERE username = ?", testUser);
        }
    }

    // ==================== 实验④：真 MySQL 验证后台联表查询与下架书可见性 ====================
    @Test
    void adminQueries_realMysqlLeftJoinAndStatusFilter() {
        String testUser = "admin_q_" + UUID.randomUUID().toString().substring(0, 8);
        Long bookId = null;
        try {
            jdbcTemplate.update("INSERT INTO t_user (username, password, role) VALUES (?, ?, 'USER')", testUser, "test_pwd");
            Book book = new Book();
            book.setTitle("后台联表验SQL书_" + testUser);
            book.setAuthor("tester");
            book.setPrice(new BigDecimal("29.00"));
            book.setStock(5);
            bookMapper.insert(book);
            bookId = book.getId();

            OrderCreateDTO dto = new OrderCreateDTO();
            dto.setBookId(bookId);
            dto.setQuantity(1);
            Order order = orderService.createOrder(testUser, dto, null);

            // 下架该书，验证后台按 status=0 能搜到它
            bookService.updateStatus(bookId, 0);
            AdminBookQuery bq = new AdminBookQuery();
            bq.setKeyword(testUser);
            bq.setStatus(0);
            PageResult<Book> bookPage = bookService.pageForAdmin(bq);
            assertEquals(1, bookPage.getTotal());
            assertEquals(0, bookPage.getList().get(0).getStatus());

            // 验证后台订单 LEFT JOIN t_user 按 orderNo 精准查到并带出买家 username
            AdminOrderQuery oq = new AdminOrderQuery();
            oq.setOrderNo(order.getOrderNo());
            oq.setStatus("PAID");
            PageResult<AdminOrderVO> orderPage = orderService.listAllOrders(oq);
            assertEquals(1, orderPage.getTotal());
            assertEquals(testUser, orderPage.getList().get(0).getUsername());
            assertEquals(order.getOrderNo(), orderPage.getList().get(0).getOrderNo());
        } finally {
            if (bookId != null) {
                jdbcTemplate.update("DELETE FROM t_order WHERE book_id = ?", bookId);
                jdbcTemplate.update("DELETE FROM book WHERE id = ?", bookId);
            }
            jdbcTemplate.update("DELETE FROM t_user WHERE username = ?", testUser);
        }
    }
}
