package org.example.demo08.service;

import org.example.demo08.common.BusinessException;
import org.example.demo08.common.RedisKeys;
import org.example.demo08.dto.OrderCreateDTO;
import org.example.demo08.entity.Book;
import org.example.demo08.entity.Order;
import org.example.demo08.entity.User;
import org.example.demo08.mapper.BookMapper;
import org.example.demo08.mapper.OrderMapper;
import org.example.demo08.mapper.UserMapper;
import org.example.demo08.service.impl.OrderServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class OrderServiceImplTest {

    @Mock
    private UserMapper userMapper;

    @Mock
    private BookMapper bookMapper;

    @Mock
    private OrderMapper orderMapper;

    @Mock
    private StringRedisTemplate srt;

    @Mock
    private ValueOperations<String, String> valueOps;

    @InjectMocks
    private OrderServiceImpl orderService;

    @Test
    void createOrderSucceed() {
        OrderCreateDTO dto = new OrderCreateDTO();
        dto.setQuantity(7);
        dto.setBookId(1L);
        User user = new User();
        user.setId(10L);
        Book book = new Book();
        book.setId(1L);
        book.setPrice(new BigDecimal("50.00"));

        when(userMapper.findByName(anyString())).thenReturn(user);
        when(bookMapper.findById(anyLong())).thenReturn(book);
        when(bookMapper.deductStock(anyLong(), anyInt())).thenReturn(1);
        when(orderMapper.insert(any(Order.class))).thenReturn(1);

        Order order = orderService.createOrder("alice", dto, null);

        assertEquals(0, new BigDecimal("350.00").compareTo(order.getTotalAmount()));
        assertEquals("PAID", order.getStatus());
        assertTrue(order.getOrderNo().startsWith("ORD"));

        verify(userMapper, times(1)).findByName(anyString());
        verify(bookMapper, times(1)).findById(anyLong());
        verify(bookMapper, times(1)).deductStock(anyLong(), anyInt());
        verify(orderMapper, times(1)).insert(any(Order.class));
        verify(srt, times(1)).delete(RedisKeys.bookDetailKey(1L));
    }

    @Test
    void createOrder_duplicateIdempotencyKey_shouldThrow400WithoutTouchingDb() {
        OrderCreateDTO dto = new OrderCreateDTO();
        dto.setBookId(1L);
        dto.setQuantity(1);
        User user = new User();
        user.setId(10L);

        when(userMapper.findByName("alice")).thenReturn(user);
        when(srt.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(RedisKeys.orderIdemKey(10L, "dup-key-1"), "1", RedisKeys.ORDER_IDEM_TTL))
                .thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> orderService.createOrder("alice", dto, "dup-key-1"));

        assertEquals(400, ex.getCode());
        assertEquals("请勿重复提交订单", ex.getMessage());
        verify(userMapper, times(1)).findByName("alice");
        verify(bookMapper, never()).findById(anyLong());
        verify(bookMapper, never()).deductStock(anyLong(), anyInt());
        verify(orderMapper, never()).insert(any(Order.class));
    }

    @Test
    void createOrder_freshIdempotencyKey_shouldAcquireAndSucceed() {
        OrderCreateDTO dto = new OrderCreateDTO();
        dto.setBookId(2L);
        dto.setQuantity(2);
        User user = new User();
        user.setId(10L);
        Book book = new Book();
        book.setId(2L);
        book.setPrice(new BigDecimal("30.00"));

        when(userMapper.findByName("alice")).thenReturn(user);
        when(srt.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(RedisKeys.orderIdemKey(10L, "fresh-k1"), "1", RedisKeys.ORDER_IDEM_TTL))
                .thenReturn(true);
        when(bookMapper.findById(2L)).thenReturn(book);
        when(bookMapper.deductStock(2L, 2)).thenReturn(1);
        when(orderMapper.insert(any(Order.class))).thenReturn(1);

        Order order = orderService.createOrder("alice", dto, "  fresh-k1  ");

        assertEquals(0, new BigDecimal("60.00").compareTo(order.getTotalAmount()));
        verify(srt, times(1)).delete(RedisKeys.bookDetailKey(2L));
    }

    @Test
    void fakeBook_shouldReturn404() {
        OrderCreateDTO dto = new OrderCreateDTO();
        dto.setBookId(1L);

        User user = new User();
        when(userMapper.findByName(anyString())).thenReturn(user);
        when(bookMapper.findById(anyLong())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> orderService.createOrder("alice", dto, null));

        assertEquals(404, ex.getCode());
        assertEquals("图书不存在,id=1", ex.getMessage());

        verify(userMapper, times(1)).findByName(anyString());
        verify(bookMapper, times(1)).findById(anyLong());
        verify(bookMapper, never()).deductStock(anyLong(), anyInt());
        verify(orderMapper, never()).insert(any(Order.class));
    }

    @Test
    void ifStockCantAfford_shouldReturn400() {
        OrderCreateDTO dto = new OrderCreateDTO();
        dto.setBookId(1L);
        dto.setQuantity(7);

        User user = new User();
        Book book = new Book();
        book.setId(1L);

        when(userMapper.findByName(anyString())).thenReturn(user);
        when(bookMapper.findById(anyLong())).thenReturn(book);
        when(bookMapper.deductStock(anyLong(), anyInt())).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class, () -> orderService.createOrder("alice", dto, null));

        assertEquals(400, ex.getCode());
        assertEquals("库存不足，下单失败", ex.getMessage());

        verify(userMapper, times(1)).findByName(anyString());
        verify(bookMapper, times(1)).findById(anyLong());
        verify(bookMapper, times(1)).deductStock(anyLong(), anyInt());
        verify(orderMapper, never()).insert(any(Order.class));
    }

    @Test
    void createOrder_unlistedBook_shouldThrow400() {
        OrderCreateDTO dto = new OrderCreateDTO();
        dto.setBookId(1L);
        dto.setQuantity(1);

        User user = new User();
        user.setId(10L);
        Book book = new Book();
        book.setId(1L);
        book.setStatus(0);

        when(userMapper.findByName("alice")).thenReturn(user);
        when(bookMapper.findById(1L)).thenReturn(book);

        BusinessException ex = assertThrows(BusinessException.class, () -> orderService.createOrder("alice", dto, null));

        assertEquals(400, ex.getCode());
        verify(bookMapper, never()).deductStock(anyLong(), anyInt());
        verify(orderMapper, never()).insert(any(Order.class));
    }

    @Test
    void cancelOrder_otherUserOrder_shouldThrow403() {
        User alice = new User();
        alice.setId(10L);
        Order bobOrder = new Order();
        bobOrder.setId(99L);
        bobOrder.setUserId(20L);
        bobOrder.setBookId(1L);
        bobOrder.setQuantity(2);
        bobOrder.setStatus("PAID");

        when(userMapper.findByName("alice")).thenReturn(alice);
        when(orderMapper.findById(99L)).thenReturn(bobOrder);

        BusinessException ex = assertThrows(BusinessException.class, () -> orderService.cancelOrder("alice", 99L));

        assertEquals(403, ex.getCode());
        verify(orderMapper, never()).cancelOrderAtomic(anyLong(), anyLong());
        verify(bookMapper, never()).restoreStock(anyLong(), anyInt());
    }

    @Test
    void cancelOrder_alreadyCancelled_shouldThrow400WithoutRestoringStock() {
        User alice = new User();
        alice.setId(10L);
        Order order = new Order();
        order.setId(99L);
        order.setUserId(10L);
        order.setBookId(1L);
        order.setQuantity(3);
        order.setStatus("CANCELLED");

        when(userMapper.findByName("alice")).thenReturn(alice);
        when(orderMapper.findById(99L)).thenReturn(order);
        when(orderMapper.cancelOrderAtomic(99L, 10L)).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class, () -> orderService.cancelOrder("alice", 99L));

        assertEquals(400, ex.getCode());
        verify(bookMapper, never()).restoreStock(anyLong(), anyInt());
    }

    @Test
    void cancelOrder_success_shouldRestoreExactOrderQuantity() {
        User alice = new User();
        alice.setId(10L);
        Order order = new Order();
        order.setId(99L);
        order.setUserId(10L);
        order.setBookId(5L);
        order.setQuantity(3);
        order.setStatus("PAID");

        when(userMapper.findByName("alice")).thenReturn(alice);
        when(orderMapper.findById(99L)).thenReturn(order);
        when(orderMapper.cancelOrderAtomic(99L, 10L)).thenReturn(1);

        orderService.cancelOrder("alice", 99L);

        verify(orderMapper, times(1)).cancelOrderAtomic(99L, 10L);
        verify(bookMapper, times(1)).restoreStock(5L, 3);
        verify(srt, times(1)).delete(RedisKeys.bookDetailKey(5L));
    }
}
