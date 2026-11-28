package com.foodhub.order.controller;

import com.foodhub.order.dto.*;
import com.foodhub.order.entity.OrderStatus;
import com.foodhub.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "order-controller", description = "Đặt hàng COD, kiểm tra mã giảm giá, theo dõi và yêu cầu hủy đơn")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/validate-voucher")
    @Operation(summary = "Kiểm tra mã khuyến mãi và tính số tiền được giảm")
    public ResponseEntity<ApiResponse<VoucherValidateResponse>> validateVoucher(
            @Valid @RequestBody VoucherValidateRequest request) {
        VoucherValidateResponse result = orderService.validateVoucher(request.getCode(), request.getSubtotal());
        return ResponseEntity.ok(ApiResponse.ok("Áp dụng mã khuyến mãi thành công", result));
    }

    @PostMapping
    @Operation(summary = "Tạo đơn hàng COD mới (từ giỏ hàng hoặc đặt ngay, hỗ trợ Idempotency-Key)")
    public ResponseEntity<ApiResponse<OrderResponse>> createOrder(
            @RequestHeader("X-User-Id") Long currentUserId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {

        OrderService.CreateOrderResult result = orderService.createOrder(currentUserId, idempotencyKey, request);
        if (result.replayed()) {
            return ResponseEntity.ok(
                    ApiResponse.ok("Đơn hàng đã được tạo trước đó (trả lại kết quả theo Idempotency-Key)", result.order()));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Đặt hàng thành công", result.order()));
    }

    @GetMapping("/my")
    @Operation(summary = "Xem danh sách lịch sử và tiến trình đơn hàng của chính mình")
    public ResponseEntity<ApiResponse<List<OrderResponse>>> getMyOrders(
            @RequestHeader("X-User-Id") Long currentUserId,
            @RequestParam(required = false) OrderStatus status) {
        List<OrderResponse> orders = orderService.getMyOrders(currentUserId, status);
        return ResponseEntity.ok(ApiResponse.ok("Lấy lịch sử đặt hàng thành công", orders));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết một đơn hàng (chỉ chủ đơn hoặc ADMIN)")
    public ResponseEntity<ApiResponse<OrderResponse>> getOrderDetail(
            @RequestHeader("X-User-Id") Long currentUserId,
            @RequestHeader("X-User-Role") String currentUserRole,
            @PathVariable Long id) {
        OrderResponse order = orderService.getOrderDetailForUser(id, currentUserId, currentUserRole);
        return ResponseEntity.ok(ApiResponse.ok("Lấy chi tiết đơn hàng thành công", order));
    }

    @RequestMapping(value = "/{id}/cancel", method = {RequestMethod.PATCH, RequestMethod.POST})
    @Operation(summary = "Gửi yêu cầu hủy đơn hàng đang Chờ xác nhận (chờ Quản trị viên duyệt)")
    public ResponseEntity<ApiResponse<OrderResponse>> cancelMyOrder(
            @RequestHeader("X-User-Id") Long currentUserId,
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CancelOrderRequest request) {
        String reason = request != null ? request.getReason() : null;
        OrderResponse updated = orderService.cancelMyPendingOrder(id, currentUserId, reason);
        return ResponseEntity.ok(ApiResponse.ok(
                "Đã gửi yêu cầu hủy đơn hàng, vui lòng chờ quản trị viên xác nhận", updated));
    }
}
