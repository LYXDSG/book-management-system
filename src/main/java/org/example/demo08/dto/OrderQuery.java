package org.example.demo08.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public class OrderQuery {

    @Min(value = 1, message = "页码从 1 开始")
    private Integer page = 1;

    @Min(value = 1, message = "每页最少 1 条")
    @Max(value = 50, message = "每页最多 50 条")
    private Integer size = 10;

    private String status;

    public int safePage() {
        return (page == null || page < 1) ? 1 : page;
    }

    public int safeSize() {
        return (size == null || size < 1) ? 10 : Math.min(size, 50);
    }

    public int offset() {
        return (safePage() - 1) * safeSize();
    }

    public String safeStatus() {
        return status == null ? "" : status.trim().toUpperCase();
    }

    public Integer getPage() {
        return page;
    }

    public void setPage(Integer page) {
        this.page = page;
    }

    public Integer getSize() {
        return size;
    }

    public void setSize(Integer size) {
        this.size = size;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
