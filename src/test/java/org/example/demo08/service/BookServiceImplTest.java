package org.example.demo08.service;

import org.example.demo08.common.BusinessException;
import org.example.demo08.common.PageResult;
import org.example.demo08.dto.BookQuery;
import org.example.demo08.entity.Book;
import org.example.demo08.mapper.BookMapper;
import org.example.demo08.mapper.OrderMapper;
import org.example.demo08.service.impl.BookServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class BookServiceImplTest {

    @Mock
    private BookMapper bookMapper;

    @Mock
    private OrderMapper orderMapper;

    @InjectMocks
    private BookServiceImpl bookService;

    @Test
    void whileKeywordIsZero_shouldSkipCalculate(){
        //1.arrange
        BookQuery dto = new BookQuery();
        dto.setKeyword("java");

        when(bookMapper.countByKeyword("java")).thenReturn(0L);

        //2.act
        PageResult<Book> pr = bookService.page(dto);

        //3.assert
        assertEquals(0,pr.getTotal());
        assertTrue(pr.getList().isEmpty());//验证是空列表
        verify(bookMapper,never()).pageByKeyword(anyString(),anyInt(),anyInt(),anyString(),anyString());
    }

    @Test
    void testUpdateMethod(){
        //1.arrange
        Book book01 = new Book();
        book01.setId(1L);

        Book book02 = new Book();
        book02.setId(2L);

        when(bookMapper.findById(2L)).thenReturn(book02);
        when(bookMapper.update(book01)).thenReturn(1);

        //2.act
        bookService.update(2L,book01);

        //3.assert
        assertEquals(2L,book01.getId());

        verify(bookMapper,times(1)).update(any(Book.class));
    }

    @Test
    void testDeleteMethod(){

        //1.arrange
        when(bookMapper.deleteById(1L)).thenReturn(0);

        //2.act&3.assert
        BusinessException ex = assertThrows(BusinessException.class,()->bookService.delete(1L));

        assertEquals(404,ex.getCode());
        assertEquals("要删除的图书不存在：id=1",ex.getMessage());
    }

    @Test
    void deleteBookWithHistoryOrders_shouldThrow400() {
        when(orderMapper.countByBookId(1L)).thenReturn(2L);

        BusinessException ex = assertThrows(BusinessException.class, () -> bookService.delete(1L));

        assertEquals(400, ex.getCode());
        verify(bookMapper, never()).deleteById(anyLong());
    }

    @Test
    void updateStatus_invalidOrNull_shouldThrow400() {
        BusinessException exNull = assertThrows(BusinessException.class, () -> bookService.updateStatus(1L, null));
        BusinessException exInvalid = assertThrows(BusinessException.class, () -> bookService.updateStatus(1L, 2));

        assertEquals(400, exNull.getCode());
        assertEquals(400, exInvalid.getCode());
        verify(bookMapper, never()).updateStatus(anyLong(), anyInt());
    }
}
