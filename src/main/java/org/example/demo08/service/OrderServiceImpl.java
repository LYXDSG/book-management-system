package org.example.demo08.service;

import org.example.demo08.common.BusinessException;
import org.example.demo08.dto.OrderCreateDTO;
import org.example.demo08.entity.Book;
import org.example.demo08.entity.Order;
import org.example.demo08.entity.User;
import org.example.demo08.mapper.BookMapper;
import org.example.demo08.mapper.OrderMapper;
import org.example.demo08.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service

public class OrderServiceImpl implements OrderService{

    private final UserMapper userMapper;
    private final BookMapper bookMapper;
    private final OrderMapper orderMapper;

    public OrderServiceImpl (UserMapper userMapper,BookMapper bookMapper,OrderMapper orderMapper){
        this.userMapper=userMapper;
        this.bookMapper=bookMapper;
        this.orderMapper=orderMapper;
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public Order createOrder(String username, OrderCreateDTO dto){
        //1.查用户
        User user = userMapper.findByName(username);
        if(user==null) throw new BusinessException(401,"用户不存在或登录状态已失效");
        //这个username要从哪里拿，做了safename没有？怎么判断登录状态的，
        //不是要token才能判断登录状态吗，为啥这里光比个名字就能判度了，
        //不是只要注册过都能在库里找到元组吗

        //2.查书
        Book book = bookMapper.findById(dto.getBookId());
        if(book==null) throw new BusinessException(404,"图书不存在,id="+dto.getBookId());

        //3.原子行锁扣库存
        int val= bookMapper.deductStock(book.getId(),dto.getQuantity());
        if(val==0) throw new BusinessException(400,"库存不足，下单失败");

        //4.后端组装
        Order order = new Order();
        //利用UUID生成No编号
        String orderNo = "ORD"+ UUID.randomUUID().toString()
                .replace("-","").substring(0,16).toUpperCase();
        order.setOrderNo(orderNo);
        order.setUserId(user.getId());
        order.setBookId(book.getId());
        order.setBookTitle(book.getTitle());
        order.setUnitPrice(book.getPrice());
        order.setQuantity(dto.getQuantity());
        //BigDecimal不能直接用*表示乘法，用multiply()+BigDecimal的.valueOf()取值
        order.setTotalAmount(book.getPrice().multiply(BigDecimal.valueOf(dto.getQuantity())));
        order.setStatus("PAID");

        orderMapper.insert(order);
        return order;
    }

    @Override
    public List<Order> listMyOrders(String username){
        User user = userMapper.findByName(username);
        if(user==null) throw new BusinessException(401,"用户不存在或登录状态已失效");
        return orderMapper.findByUserId(user.getId());
    }
}
