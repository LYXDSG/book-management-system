package org.example.demo08.service.impl;

import org.example.demo08.common.BusinessException;
import org.example.demo08.common.PageResult;
import org.example.demo08.common.RedisKeys;
import org.example.demo08.common.Result;
import org.example.demo08.dto.AdminOrderQuery;
import org.example.demo08.dto.OrderCreateDTO;
import org.example.demo08.dto.OrderQuery;
import org.example.demo08.entity.Book;
import org.example.demo08.entity.Order;
import org.example.demo08.entity.User;
import org.example.demo08.mapper.BookMapper;
import org.example.demo08.mapper.OrderMapper;
import org.example.demo08.mapper.UserMapper;
import org.example.demo08.service.OrderService;
import org.example.demo08.vo.AdminOrderVO;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service

public class OrderServiceImpl implements OrderService {

    private final UserMapper userMapper;
    private final BookMapper bookMapper;
    private final OrderMapper orderMapper;
    private final StringRedisTemplate srt;

    public OrderServiceImpl (UserMapper userMapper,BookMapper bookMapper,OrderMapper orderMapper,StringRedisTemplate srt){
        this.userMapper=userMapper;
        this.bookMapper=bookMapper;
        this.orderMapper=orderMapper;
        this.srt=srt;
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    //26.12.27新增判断幂等
    public Order createOrder(String username, OrderCreateDTO dto,String idempotencyKey){

        //1.查用户
        User user = userMapper.findByName(username);
        if(user==null) throw new BusinessException(401,"用户不存在或登录状态已失效");
        //这个username要从哪里拿，做了safename没有？怎么判断登录状态的，
        //不是要token才能判断登录状态吗，为啥这里光比个名字就能判度了，
        //不是只要注册过都能在库里找到元组吗

        //没传幂等键跳过，兼容老调用
        if(idempotencyKey!=null&&!idempotencyKey.isBlank()){
            //拼出用户隔离的幂等key
            String idemKey = RedisKeys.orderIdemKey(user.getId(),idempotencyKey.trim());
            //原子抢占
            Boolean ok = srt.opsForValue().setIfAbsent(idemKey,"1",RedisKeys.ORDER_IDEM_TTL);
            //判失败
            if(!Boolean.TRUE.equals(ok)) throw new BusinessException(400,"请勿重复提交订单");
        }

        //2.查书
        Book book = bookMapper.findById(dto.getBookId());
        if(book==null) throw new BusinessException(404,"图书不存在,id="+dto.getBookId());

        //新增检查状态
        if(book.getStatus()==null||book.getStatus()!=1) throw new BusinessException(400,"该图书不处于在售状态");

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
        //买完下单和取消订单这种修改库存的都要删Redis里的缓存就旧数据
        //否则数据对应不上，删除之后重新请求一次又会写入新的正确缓存的
        srt.delete(RedisKeys.bookDetailKey(book.getId()));
        return order;
    }

    @Override
    public PageResult<Order> listMyOrders(String username, OrderQuery query){
        User user = userMapper.findByName(username);
        if(user==null) throw new BusinessException(401,"用户不存在或登录状态已失效");

        //先查总数，没有就返回空pageResult
        long total = orderMapper.countByUserId(user.getId(),query.safeStatus());
        if(total==0) return new PageResult<>(0,query.safePage(),query.safeSize(),List.of());

        //再查当前页数据
        List<Order> list = orderMapper.pageByUserId(user.getId(),query.safeStatus(),query.offset(),query.safeSize());

        //包装成PageResult返回
        return new PageResult<Order>(total,query.safePage(),query.safeSize(),list);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public void cancelOrder(String username,Long orderId){
        //1.先认人
        User user = userMapper.findByName(username);
        if(user==null) throw new BusinessException(401,"用户不存在或登录状态已失效");

        //2.找单+防水平越权
        Order order = orderMapper.findById(orderId);
        if(order==null) throw new BusinessException(404,"订单不存在");
        if(!order.getUserId().equals(user.getId())) throw new BusinessException(403,"用户名有误,无法取消其他用户的订单");

        //3.原子改状态
        int rows = orderMapper.cancelOrderAtomic(orderId,user.getId());
        if(rows==0)throw new BusinessException(400,"找不到对应订单或订单已取消");

        //4.按权威账本回补库存+事务兜底
        bookMapper.restoreStock(order.getBookId(),order.getQuantity());
        //删Redis旧缓存
        srt.delete(RedisKeys.bookDetailKey(order.getBookId()));
    }

    @Override
    public PageResult<AdminOrderVO> listAllOrders(AdminOrderQuery query) {
        long total = orderMapper.countForAdmin(query.safeStatus(),query.safeOrderNo());
        if(total==0) return new PageResult<>(0,query.safePage(),query.safeSize(),List.of());
        List<AdminOrderVO> list = orderMapper.pageForAdmin(query.safeStatus(),query.safeOrderNo(),query.offset(),query.safeSize());
        return new PageResult<>(total,query.safePage(),query.safeSize(),list);
    }
}
