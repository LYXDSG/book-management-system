package org.example.demo08.mapper;

import org.apache.ibatis.annotations.*;
import org.example.demo08.common.PageResult;
import org.example.demo08.entity.Order;
import org.example.demo08.vo.AdminOrderVO;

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

    @Select("select count(*) from t_order where book_id=#{bookId}")
    long countByBookId(@Param("bookId")Long bookId);

    //支持可选status过滤，
    //Q1：为啥offset和size要用int，因为要计算，能不能用Integer，我记得当时说Integer包装类可以为null优先选来着
    //Q2：这里这个可选status过滤是怎么实现的，分析一下sql
    @Select("select * from t_order where user_id = #{userId} " +
            "and ( #{status} is null or #{status}='' or status=#{status}) " +
            "order by id desc " +
            "limit #{offset},#{size}")
    List<Order> pageByUserId(@Param("userId")Long userId,@Param("status")String status,
                             @Param("offset")int offset,@Param("size")int size);

    @Select("select count(*) from t_order where user_id = #{userId} " +
            "and ( #{status} is null or #{status}='' or status=#{status}) ")
    long countByUserId(@Param("userId")Long userId,@Param("status")String status);

    //@Param具体哪些常见用法来着，复习一下
    @Select("select * from t_order where id=#{id}")
    Order findById(@Param("id")Long id);

    //修改订单状态，要和补货搭配使用
    //为什么不写成Java先查status.euqals('PAID')再update?
    //只在Java里面查status，由于Java里查和数据库改之间有时间差
    //如果此时有新的请求会导致多个请求同时执行，在第一个请求执行完修改订单状态之后
    //由于只写了where id =#{id}，没有status，第二个请求触发“当前读”，
    //读到了status已经变成cancelled了，但没有限制只有status='PAID'才执行，
    //所以还是会执行，把本来就已经
    //是cancelled的订单又设一次cancelled，最终造成的结果就是两个请求都顺利执行
    //然后调用补货，导致取消一次订单却补了两件货

    //如果status写在where后面的话，第二个请求等第一个请求执行完之后触发update
    //的强制“当前读”，读到订单已经cancelled了，不满足status='PAID'就会失效，正常结算
    @Update("update t_order set status='CANCELLED' where id=#{id} " +
            "and user_id =#{userId} and status='PAID'")
    int cancelOrderAtomic(@Param("id")Long id,@Param("userId")Long userId);

    @Select("select o.*,u.username from t_order o left join t_user u on o.user_id=u.id " +
            "where (#{status} is null or #{status}='' or o.status =#{status}) " +
            "and (#{orderNo} is null or #{orderNo}='' or o.order_no like concat('%',#{orderNo},'%')) " +
            "order by o.id desc " +
            "limit #{offset},#{size}")
    List<AdminOrderVO> pageForAdmin(@Param("status")String status, @Param("orderNo")String orderNo,
                                          @Param("offset")int offset, @Param("size")int size);
    //Q1：为啥要这个OrderNo入参，这玩意儿不是纯杂乱编码吗，怎么用这个分啊，加上每次调用还要多一个参数，这里的必要性是什么
    //Q2：这里的status和orderNo是怎么查的，解释一下sql的where逻辑
    //Q3：sql里面给表取别名生效范围是多大，只在本sql里有效还是全局有效
    //Q4：为啥这里没用按sortBy和order，订单项不用排序方式吗还是只是暂时没加

    @Select("select count(*) from t_order o " +
            "where (#{status} is null or #{status}='' or o.status=#{status}) " +
            "and (#{orderNo} is null or #{orderNo}='' or o.order_no like concat('%',#{orderNo},'%'))")
    long countForAdmin(@Param("status")String status, @Param("orderNo")String orderNo);
}
