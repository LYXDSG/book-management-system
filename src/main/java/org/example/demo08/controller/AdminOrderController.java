package org.example.demo08.controller;

import jakarta.validation.Valid;
import org.example.demo08.common.PageResult;
import org.example.demo08.common.RequireRole;
import org.example.demo08.common.Result;
import org.example.demo08.dto.AdminOrderQuery;
import org.example.demo08.entity.Book;
import org.example.demo08.service.OrderService;
import org.example.demo08.vo.AdminOrderVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/orders")
@RequireRole("ADMIN")
public class AdminOrderController {
    private final OrderService orderService;
    public AdminOrderController (OrderService orderService){
        this.orderService=orderService;
    }

    @GetMapping
    public Result<PageResult<AdminOrderVO>> page(@Valid AdminOrderQuery query){
        return Result.ok("查询成功",orderService.listAllOrders(query));
    }
}
