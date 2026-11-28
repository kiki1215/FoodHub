package com.foodhub.order.dto;

import jakarta.validation.constraints.NotNull;

public class HandleCancelRequestDto {

    @NotNull(message = "Vui lòng chọn phê duyệt hoặc từ chối yêu cầu hủy")
    private Boolean approve;

    public Boolean getApprove() {
        return approve;
    }

    public void setApprove(Boolean approve) {
        this.approve = approve;
    }
}
