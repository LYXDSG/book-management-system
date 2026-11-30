package org.example.demo08.service;

import org.example.demo08.common.BusinessException;
import org.example.demo08.dto.OrderCreateDTO;
import org.example.demo08.entity.Book;
import org.example.demo08.entity.Order;
import org.example.demo08.entity.User;
import org.example.demo08.mapper.BookMapper;
import org.example.demo08.mapper.OrderMapper;
import org.example.demo08.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;


import java.math.BigDecimal;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
@ExtendWith(MockitoExtension.class)

public class OrderServiceImplTest {

    @Mock
    private UserMapper userMapper;

    @Mock
    private BookMapper bookMapper;

    @Mock
    private OrderMapper orderMapper;

    @InjectMocks
    private OrderServiceImpl orderService;

    @Test
    void createOrderSucceed(){
        //1.arrange
        OrderCreateDTO dto =new OrderCreateDTO();
        dto.setQuantity(7);
        dto.setBookId(1L);
        User user = new User();
        Book book = new Book();
        book.setId(1L);
        book.setPrice(new BigDecimal("50.00"));
        //BigDecimal类型怎么设置，int怎么转BigDecimal

        when(userMapper.findByName(anyString())).thenReturn(user);
        when(bookMapper.findById(anyLong())).thenReturn(book);
        when(bookMapper.deductStock(anyLong(),anyInt())).thenReturn(1);
        when(orderMapper.insert(any(Order.class))).thenReturn(1);
        //2.act
        Order order = orderService.createOrder("alice",dto);

        //3.assert
        assertEquals(0,new BigDecimal("350.00").compareTo(order.getTotalAmount()));
        assertEquals("PAID",order.getStatus());
        assertTrue(order.getOrderNo().startsWith("ORD"));

        verify(userMapper,times(1)).findByName(anyString());
        verify(bookMapper,times(1)).findById(anyLong());
        verify(bookMapper,times(1)).deductStock(anyLong(),anyInt());
        verify(orderMapper,times(1)).insert(any(Order.class));
    }

    @Test
    void fakeBook_shouldReturn404(){
        //1.arrange
        OrderCreateDTO dto = new OrderCreateDTO();
        dto.setBookId(1L);

        User user = new User();
        //造个空对象过关就行
        when(userMapper.findByName(anyString())).thenReturn(user);
        when(bookMapper.findById(anyLong())).thenReturn(null);

        //2.act&3.assert
        BusinessException ex = assertThrows(BusinessException.class,()->orderService.createOrder("alice",dto));

        assertEquals(404,ex.getCode());
        assertEquals("图书不存在,id=1",ex.getMessage());

        verify(userMapper,times(1)).findByName(anyString());
        verify(bookMapper,times(1)).findById(anyLong());
        verify(bookMapper,never()).deductStock(anyLong(),anyInt());
        verify(orderMapper,never()).insert(any(Order.class));
    }

    @Test
    void ifStockCantAfford_shouldReturn400(){
        //1.arrange
        OrderCreateDTO dto = new OrderCreateDTO();
        dto.setBookId(1L);
        dto.setQuantity(7);

        User user = new User();

        Book book =new Book();
        book.setId(1L);

        when(userMapper.findByName(anyString())).thenReturn(user);
        when(bookMapper.findById(anyLong())).thenReturn(book);
        when(bookMapper.deductStock(anyLong(),anyInt())).thenReturn(0);

        //2.act&3.assert
        BusinessException ex = assertThrows(BusinessException.class,()->orderService.createOrder("alice",dto));

        assertEquals(400,ex.getCode());
        assertEquals("库存不足，下单失败",ex.getMessage());

        verify(userMapper,times(1)).findByName(anyString());
        verify(bookMapper,times(1)).findById(anyLong());
        verify(bookMapper,times(1)).deductStock(anyLong(),anyInt());
        verify(orderMapper,never()).insert(any(Order.class));
    }
}
