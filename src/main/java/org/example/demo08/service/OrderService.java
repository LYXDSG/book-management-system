package org.example.demo08.service;

import org.example.demo08.common.PageResult;
import org.example.demo08.dto.AdminOrderQuery;
import org.example.demo08.dto.OrderCreateDTO;
import org.example.demo08.dto.OrderQuery;
import org.example.demo08.entity.Order;
import org.example.demo08.vo.AdminOrderVO;

import java.util.List;

public interface OrderService {
   //创建订单
    Order createOrder(String username, OrderCreateDTO dto,String idempotencyKey);//idempotency: 幂等

    //查看我的订单
    PageResult<Order> listMyOrders(String username, OrderQuery query);

    //新增管理员查看订单
    PageResult<AdminOrderVO> listAllOrders(AdminOrderQuery query);

    //取消订单
    void cancelOrder(String username,Long orderId);
}
