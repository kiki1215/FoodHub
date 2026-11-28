package com.foodhub.menu.controller;

import com.foodhub.menu.dto.ApiResponse;
import com.foodhub.menu.exception.AppException;
import com.foodhub.menu.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/stats/menu")
@Tag(name = "admin-menu-stats-controller", description = "Thống kê tổng quan thực đơn cho Dashboard (ADMIN)")
public class AdminMenuStatsController {

    private final ProductService productService;

    public AdminMenuStatsController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    @Operation(summary = "Lấy số liệu thống kê tổng món ăn, món đang bán, hết hàng và số danh mục")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMenuStats(
            @RequestHeader("X-User-Role") String role) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new AppException(HttpStatus.FORBIDDEN, "Bạn không có quyền truy cập chức năng quản trị");
        }
        return ResponseEntity.ok(ApiResponse.ok("Lấy thống kê thực đơn thành công", productService.getMenuStats()));
    }
}
