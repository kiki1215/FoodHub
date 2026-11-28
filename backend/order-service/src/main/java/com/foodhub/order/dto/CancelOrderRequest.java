package com.foodhub.order.dto;

import jakarta.validation.constraints.Size;

public class CancelOrderRequest {

    @Size(max = 300, message = "Lý do hủy đơn tối đa 300 ký tự")
    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}

