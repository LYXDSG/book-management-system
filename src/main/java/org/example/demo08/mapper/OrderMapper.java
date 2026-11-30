package org.example.demo08.mapper;

import org.apache.ibatis.annotations.*;
import org.example.demo08.entity.Order;

import java.util.List;

@Mapper

public interface OrderMapper {
    @Select("select * from t_order where user_id=#{userId} order by id desc ")
        //order是关键字不能当表名，所以表名是t_order
    List<Order> findByUserId(@Param("userId") Long userId);
        //一个用户可以有多个订单，所以List<>集合接收

    @Insert("insert into t_order (order_no,user_id,book_id,book_title,unit_price,quantity,total_amount,status)" +
            " values (#{orderNo},#{userId},#{bookId},#{bookTitle},#{unitPrice},#{quantity},#{totalAmount},#{status})")
    @Options(useGeneratedKeys=true,keyProperty="id")
    int insert (Order order);
}
