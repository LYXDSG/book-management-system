package org.example.demo08.dto;

/**
 * 管理员查询图书分页入参（继承 BookQuery 的分页/搜索/排序白名单，新增可选 status 筛选：null=全部, 1=在售, 0=下架）。
 */
public class AdminBookQuery extends BookQuery {

    private Integer status;

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
