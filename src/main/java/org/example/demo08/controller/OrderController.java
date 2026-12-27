package org.example.demo08.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.example.demo08.common.PageResult;
import org.example.demo08.common.Result;
import org.example.demo08.common.UserContext;
import org.example.demo08.dto.OrderCreateDTO;
import org.example.demo08.dto.OrderQuery;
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
//    public Result<Order> createOrder(HttpServletRequest request,
//    @RequestBody @Valid OrderCreateDTO dto){
//        String username = (String)request.getAttribute(LoginInterceptor.LOGIN_USER);
//        Order order=orderService.createOrder(username,dto);
//        return Result.ok("下单成功",order);
//    }
    //26.12.25 改为ThreadLocal写法，上面留一个样板
    public Result<Order> createOrder(@RequestBody @Valid OrderCreateDTO dto,
                                     //required=false是为了兼容没带这个header的老调用
                                     @RequestHeader(value="Idempotency-Key",required=false)String idempotencyKey){
        String username = UserContext.getUsername();
        Order order=orderService.createOrder(username,dto,idempotencyKey);
        return Result.ok("下单成功",order);
    }

    @GetMapping
    public Result<PageResult<Order>> listMyOrders(
            //GetMapping没有JSON不能用@RequestBody
            @Valid OrderQuery query) {
        String username = UserContext.getUsername();
        return Result.ok(orderService.listMyOrders(username,query));
    }

    @PostMapping("/{id}/cancel")
    public Result<Void> cancelOrder(@PathVariable Long id){
        String username = UserContext.getUsername();
        orderService.cancelOrder(username,id);
        return Result.ok("订单已取消，库存已回补",null);
    }
}
