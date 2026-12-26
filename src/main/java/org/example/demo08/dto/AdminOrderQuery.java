package org.example.demo08.dto;

/**
 * 管理员查询全站订单入参（继承 OrderQuery 的分页/状态筛选，新增可选订单号模糊查询 orderNo）。
 */
public class AdminOrderQuery extends OrderQuery {

    private String orderNo;

    public String safeOrderNo() {
        return orderNo == null ? "" : orderNo.trim();
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }
}
