package org.example.demo08.service;

import org.example.demo08.common.BusinessException;
import org.example.demo08.common.PageResult;
import org.example.demo08.common.RedisKeys;
import org.example.demo08.dto.BookQuery;
import org.example.demo08.entity.Book;
import org.example.demo08.mapper.BookMapper;
import org.example.demo08.mapper.OrderMapper;
import org.example.demo08.service.impl.BookServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class BookServiceImplTest {

    @Mock
    private BookMapper bookMapper;

    @Mock
    private OrderMapper orderMapper;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private StringRedisTemplate srt;

    @Mock
    private ValueOperations<String, String> valueOps;

    @InjectMocks
    private BookServiceImpl bookService;

    @Test
    void whileKeywordIsZero_shouldSkipCalculate() {
        BookQuery dto = new BookQuery();
        dto.setKeyword("java");

        when(bookMapper.countByKeyword("java")).thenReturn(0L);

        PageResult<Book> pr = bookService.page(dto);

        assertEquals(0, pr.getTotal());
        assertTrue(pr.getList().isEmpty());
        verify(bookMapper, never()).pageByKeyword(anyString(), anyInt(), anyInt(), anyString(), anyString());
    }

    @Test
    void getById_cacheHit_shouldReturnDirectlyWithoutQueryingMysql() {
        Book cachedBook = new Book();
        cachedBook.setId(3L);
        cachedBook.setTitle("三体");
        cachedBook.setPrice(new BigDecimal("59.00"));
        String json = objectMapper.writeValueAsString(cachedBook);

        when(srt.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(RedisKeys.bookDetailKey(3L))).thenReturn(json);

        Book result = bookService.getById(3L);

        assertEquals("三体", result.getTitle());
        verify(bookMapper, never()).findById(anyLong());
    }

    @Test
    void getById_nullSentinelHit_shouldThrow404WithoutQueryingMysql() {
        when(srt.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(RedisKeys.bookDetailKey(99999L))).thenReturn(RedisKeys.NULL_CACHE_VALUE);

        BusinessException ex = assertThrows(BusinessException.class, () -> bookService.getById(99999L));

        assertEquals(404, ex.getCode());
        verify(bookMapper, never()).findById(anyLong());
    }

    @Test
    void getById_cacheMissAndFoundInDb_shouldBackfillRedisWithRandomJitterTtl() {
        Book dbBook = new Book();
        dbBook.setId(5L);
        dbBook.setTitle("深入理解计算机系统");
        dbBook.setPrice(new BigDecimal("139.00"));

        when(srt.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(RedisKeys.bookDetailKey(5L))).thenReturn(null);
        when(bookMapper.findById(5L)).thenReturn(dbBook);

        Book result = bookService.getById(5L);

        assertEquals("深入理解计算机系统", result.getTitle());
        ArgumentCaptor<Duration> ttlCaptor = ArgumentCaptor.forClass(Duration.class);
        verify(valueOps, times(1)).set(eq(RedisKeys.bookDetailKey(5L)), anyString(), ttlCaptor.capture());
        long seconds = ttlCaptor.getValue().getSeconds();
        assertTrue(seconds >= 1800 && seconds < 2100, "随机防雪崩 TTL 应在 30min~35min 之间，实际=" + seconds);
    }

    @Test
    void getById_cacheMissAndNotInDb_shouldCacheNullSentinel60sAndThrow404() {
        when(srt.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(RedisKeys.bookDetailKey(88888L))).thenReturn(null);
        when(bookMapper.findById(88888L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> bookService.getById(88888L));

        assertEquals(404, ex.getCode());
        verify(valueOps, times(1)).set(
                RedisKeys.bookDetailKey(88888L),
                RedisKeys.NULL_CACHE_VALUE,
                RedisKeys.NULL_CACHE_TTL
        );
    }

    @Test
    void testUpdateMethod() {
        Book book01 = new Book();
        book01.setId(1L);

        Book book02 = new Book();
        book02.setId(2L);

        when(bookMapper.findById(2L)).thenReturn(book02);
        when(bookMapper.update(book01)).thenReturn(1);

        bookService.update(2L, book01);

        assertEquals(2L, book01.getId());
        verify(bookMapper, times(1)).update(any(Book.class));
        verify(srt, times(1)).delete(RedisKeys.bookDetailKey(2L));
    }

    @Test
    void testDeleteMethod() {
        when(bookMapper.deleteById(1L)).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class, () -> bookService.delete(1L));

        assertEquals(404, ex.getCode());
        assertEquals("要删除的图书不存在：id=1", ex.getMessage());
        verify(srt, never()).delete(anyString());
    }

    @Test
    void deleteBookWithHistoryOrders_shouldThrow400() {
        when(orderMapper.countByBookId(1L)).thenReturn(2L);

        BusinessException ex = assertThrows(BusinessException.class, () -> bookService.delete(1L));

        assertEquals(400, ex.getCode());
        verify(bookMapper, never()).deleteById(anyLong());
        verify(srt, never()).delete(anyString());
    }

    @Test
    void updateStatus_invalidOrNull_shouldThrow400() {
        BusinessException exNull = assertThrows(BusinessException.class, () -> bookService.updateStatus(1L, null));
        BusinessException exInvalid = assertThrows(BusinessException.class, () -> bookService.updateStatus(1L, 2));

        assertEquals(400, exNull.getCode());
        assertEquals(400, exInvalid.getCode());
        verify(bookMapper, never()).updateStatus(anyLong(), anyInt());
        verify(srt, never()).delete(anyString());
    }
}
