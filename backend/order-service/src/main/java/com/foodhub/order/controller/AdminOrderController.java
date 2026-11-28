package com.foodhub.order.controller;

import com.foodhub.order.dto.*;
import com.foodhub.order.entity.OrderStatus;
import com.foodhub.order.exception.AppException;
import com.foodhub.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "admin-order-controller", description = "Quản trị đơn hàng, duyệt yêu cầu hủy và thống kê doanh thu (ADMIN)")
public class AdminOrderController {

    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/api/admin/orders")
    @Operation(summary = "Danh sách đơn hàng có tìm kiếm mã đơn, lọc trạng thái và lọc yêu cầu hủy chờ duyệt")
    public ResponseEntity<ApiResponse<PageResponse<OrderResponse>>> listOrders(
            @RequestHeader("X-User-Role") String role,
            @RequestParam(required = false) String orderCode,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) Boolean cancelRequested,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        requireAdmin(role);
        PageResponse<OrderResponse> result = orderService.searchAdminOrders(
                orderCode, status, cancelRequested, page, size);
        return ResponseEntity.ok(ApiResponse.ok("Lấy danh sách đơn hàng thành công", result));
    }

    @GetMapping("/api/admin/orders/{id}")
    @Operation(summary = "Xem chi tiết đơn hàng bất kỳ (ADMIN)")
    public ResponseEntity<ApiResponse<OrderResponse>> getOrderDetail(
            @RequestHeader("X-User-Role") String role,
            @PathVariable Long id) {
        requireAdmin(role);
        OrderResponse order = orderService.getAdminOrderDetail(id);
        return ResponseEntity.ok(ApiResponse.ok("Lấy chi tiết đơn hàng thành công", order));
    }

    @PatchMapping("/api/admin/orders/{id}/status")
    @Operation(summary = "Cập nhật trạng thái xử lý đơn hàng theo quy tắc 6 trạng thái")
    public ResponseEntity<ApiResponse<OrderResponse>> updateOrderStatus(
            @RequestHeader("X-User-Role") String role,
            @PathVariable Long id,
            @Valid @RequestBody UpdateOrderStatusRequest request) {
        requireAdmin(role);
        OrderResponse updated = orderService.updateOrderStatus(id, request.getStatus());
        return ResponseEntity.ok(ApiResponse.ok("Cập nhật trạng thái đơn hàng thành công", updated));
    }

    @RequestMapping(
            value = "/api/admin/orders/{id}/cancel-request",
            method = {RequestMethod.PATCH, RequestMethod.POST})
    @Operation(summary = "Phê duyệt (hủy đơn & hoàn kho) hoặc từ chối yêu cầu hủy đơn của khách hàng")
    public ResponseEntity<ApiResponse<OrderResponse>> handleCancelRequest(
            @RequestHeader("X-User-Role") String role,
            @PathVariable Long id,
            @Valid @RequestBody HandleCancelRequestDto request) {
        requireAdmin(role);
        boolean approve = Boolean.TRUE.equals(request.getApprove());
        OrderResponse updated = orderService.handleAdminCancelRequest(id, approve);
        String msg = approve
                ? "Đã xác nhận hủy đơn hàng theo yêu cầu của khách"
                : "Đã từ chối yêu cầu hủy đơn hàng";
        return ResponseEntity.ok(ApiResponse.ok(msg, updated));
    }

    @GetMapping("/api/admin/stats/orders")
    @Operation(summary = "Lấy thống kê tổng đơn hàng, doanh thu đơn hoàn thành và top món bán chạy theo tháng")
    public ResponseEntity<ApiResponse<OrderStatsResponse>> getOrderStats(
            @RequestHeader("X-User-Role") String role,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(defaultValue = "5") int topLimit) {
        requireAdmin(role);
        OrderStatsResponse stats = orderService.getOrderStats(year, month, topLimit);
        return ResponseEntity.ok(ApiResponse.ok("Lấy thống kê đơn hàng và doanh thu thành công", stats));
    }

    private void requireAdmin(String role) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new AppException(HttpStatus.FORBIDDEN, "Bạn không có quyền truy cập chức năng quản trị");
        }
    }
}
