package org.example.demo08.service;

import org.example.demo08.dto.OrderCreateDTO;
import org.example.demo08.entity.Order;

import java.util.List;

public interface OrderService {
   //创建订单
    Order createOrder(String username, OrderCreateDTO dto);

    //查看我的订单
    List<Order> listMyOrders(String username);
}
