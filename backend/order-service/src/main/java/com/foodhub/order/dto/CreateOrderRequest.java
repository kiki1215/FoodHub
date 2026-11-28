package com.foodhub.order.dto;

import com.foodhub.order.entity.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public class CreateOrderRequest {

    @NotBlank(message = "Tên người nhận không được để trống")
    @Size(min = 2, max = 100, message = "Tên người nhận phải từ 2 đến 100 ký tự")
    private String receiverName;

    @NotBlank(message = "Số điện thoại người nhận không được để trống")
    @Pattern(regexp = "^(0|\\+84)[0-9]{8,10}$", message = "Số điện thoại người nhận không đúng định dạng Việt Nam")
    private String receiverPhone;

    @NotBlank(message = "Địa chỉ giao hàng không được để trống")
    @Size(min = 5, max = 300, message = "Địa chỉ giao hàng phải từ 5 đến 300 ký tự")
    private String shippingAddress;

    @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
    private String note;

    private PaymentMethod paymentMethod = PaymentMethod.COD;

    private Boolean confirmPriceChange = false;

    @Size(max = 40, message = "Mã khuyến mãi tối đa 40 ký tự")
    private String voucherCode;

    // Tùy chọn: nếu gửi danh sách món trực tiếp từ nút "Đặt hàng" ở trang Chi tiết món ăn (không qua giỏ hàng)
    @Valid
    private List<DirectOrderItemRequest> items;

    public static class DirectOrderItemRequest {
        @NotNull(message = "Mã món ăn không được để trống")
        private Long productId;

        @NotNull(message = "Số lượng không được để trống")
        @Min(value = 1, message = "Số lượng món phải lớn hơn 0")
        @Max(value = 99, message = "Số lượng tối đa 99")
        private Integer quantity;

        private BigDecimal expectedUnitPrice;

        public Long getProductId() {
            return productId;
        }

        public void setProductId(Long productId) {
            this.productId = productId;
        }

        public Integer getQuantity() {
            return quantity;
        }

        public void setQuantity(Integer quantity) {
            this.quantity = quantity;
        }

        public BigDecimal getExpectedUnitPrice() {
            return expectedUnitPrice;
        }

        public void setExpectedUnitPrice(BigDecimal expectedUnitPrice) {
            this.expectedUnitPrice = expectedUnitPrice;
        }
    }

    public String getReceiverName() {
        return receiverName;
    }

    public void setReceiverName(String receiverName) {
        this.receiverName = receiverName;
    }

    public String getReceiverPhone() {
        return receiverPhone;
    }

    public void setReceiverPhone(String receiverPhone) {
        this.receiverPhone = receiverPhone;
    }

    public String getShippingAddress() {
        return shippingAddress;
    }

    public void setShippingAddress(String shippingAddress) {
        this.shippingAddress = shippingAddress;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public Boolean getConfirmPriceChange() {
        return confirmPriceChange;
    }

    public void setConfirmPriceChange(Boolean confirmPriceChange) {
        this.confirmPriceChange = confirmPriceChange;
    }

    public String getVoucherCode() {
        return voucherCode;
    }

    public void setVoucherCode(String voucherCode) {
        this.voucherCode = voucherCode;
    }

    public List<DirectOrderItemRequest> getItems() {
        return items;
    }

    public void setItems(List<DirectOrderItemRequest> items) {
        this.items = items;
    }
}
