package org.example.demo08.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.example.demo08.common.Result;
import org.example.demo08.dto.OrderCreateDTO;
import org.example.demo08.entity.Order;
import org.example.demo08.interceptor.LoginInterceptor;
import org.example.demo08.service.OrderService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orderService;
    public OrderController(OrderService orderService){
        this.orderService=orderService;
    }

    @PostMapping
    //记住这个username的取法
    public Result<Order> createOrder(HttpServletRequest request,
    @RequestBody @Valid OrderCreateDTO dto){
        String username = (String)request.getAttribute(LoginInterceptor.LOGIN_USER);
        Order order=orderService.createOrder(username,dto);
        return Result.ok("下单成功",order);
    }

    @GetMapping
    public Result<List<Order>> ListMyOrders(HttpServletRequest request){
        return Result.ok(orderService.listMyOrders((String)request.getAttribute(LoginInterceptor.LOGIN_USER)));
    }
}
