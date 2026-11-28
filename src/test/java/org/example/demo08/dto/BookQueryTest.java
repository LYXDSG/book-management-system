package org.example.demo08.dto;

import org.example.demo08.entity.Book;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class BookQueryTest {
    @Test
    void safeAct_success_shouldReturnSameValue(){
        //1.arrange
        BookQuery bq = new BookQuery();
        bq.setSortBy("price");
        bq.setOrder("asc");

        //2.act&3.assert
        assertEquals("price",bq.safeSortBy());
        assertEquals("asc",bq.safeOrder());

    }

    @Test
    void safeAct_fail_shouldReturnSetValue(){
        //1.arrange
        BookQuery bq = new BookQuery();
        bq.setSortBy("price,drop table book");
        bq.setOrder("");

        //2.act&3.assert
        assertEquals("id",bq.safeSortBy());
        assertEquals("desc",bq.safeOrder());

        //4.retest other value
        bq.setSortBy(null);
        bq.setOrder("abc");

        assertEquals("id",bq.safeSortBy());
        assertEquals("desc",bq.safeOrder());

        bq.setSortBy("");
        bq.setOrder(null);

        assertEquals("id",bq.safeSortBy());
        assertEquals("desc",bq.safeOrder());

    }

    @Test
    void testMethod_offSetAndMethod_safeKeyword(){
        //1.arrange
        BookQuery bq = new BookQuery();
        bq.setPage(3);
        bq.setSize(10);
        bq.setKeyword(" java ");

        //2.Act&3.Assert
        assertEquals(20,bq.offset());
        assertEquals("java",bq.safeKeyword());

        //4.retest
        bq.setKeyword(null);

        assertEquals("",bq.safeKeyword());
    }
}
