package org.example.demo08.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class OrderCreateDTO {
    //仅传bookId和quantity
    @NotNull(message="图书id不能为空")
    private Long bookId;

    @NotNull(message="购买本数不能为空，不能为空格")
    @Min(1)
    @Max(99)
    private Integer quantity;

    public Long getBookId() {
        return bookId;
    }

    public void setBookId(Long bookId) {
        this.bookId = bookId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
