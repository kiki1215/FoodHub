package com.foodhub.menu.controller;

import com.foodhub.menu.dto.ApiResponse;
import com.foodhub.menu.dto.BatchProductRequest;
import com.foodhub.menu.dto.ProductCheckResponse;
import com.foodhub.menu.dto.ProductResponse;
import com.foodhub.menu.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Các API nội bộ chỉ dùng cho giao tiếp service-to-service trong mạng Docker (Cart, Order, AI).
 * KHÔNG định tuyến /internal/** qua API Gateway.
 */
@RestController
@RequestMapping("/internal/products")
@Tag(name = "internal-product-controller", description = "API nội bộ liên dịch vụ (Cart / Order / AI Service)")
public class InternalProductController {

    private final ProductService productService;

    public InternalProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/{id}/check")
    @Operation(summary = "Kiểm tra tồn tại, giá bán và tồn kho khả dụng của món ăn (nội bộ)")
    public ResponseEntity<ApiResponse<ProductCheckResponse>> checkProduct(@PathVariable Long id) {
        ProductCheckResponse result = productService.checkProduct(id);
        return ResponseEntity.ok(ApiResponse.ok("Kiểm tra thông tin món ăn thành công", result));
    }

    @GetMapping("/{id}/exists")
    @Operation(summary = "Kiểm tra nhanh món ăn có tồn tại hay không (nội bộ)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkProductExists(@PathVariable Long id) {
        boolean exists = productService.existsById(id);
        return ResponseEntity.ok(ApiResponse.ok("Kiểm tra tồn tại món ăn thành công",
                Map.of("id", id, "exists", exists)));
    }

    @PostMapping("/batch")
    @Operation(summary = "Lấy thông tin nhiều món ăn theo danh sách ID (nội bộ)")
    public ResponseEntity<ApiResponse<List<ProductResponse>>> getProductsBatch(
            @Valid @RequestBody BatchProductRequest request) {
        List<ProductResponse> products = productService.getProductsByIds(request.getIds());
        return ResponseEntity.ok(ApiResponse.ok("Lấy danh sách món ăn theo ID thành công", products));
    }

    @GetMapping("/best-sellers")
    @Operation(summary = "Lấy danh sách món bán chạy theo khung giờ cho AI Service (nội bộ)")
    public ResponseEntity<ApiResponse<List<ProductResponse>>> getBestSellers(
            @RequestParam(defaultValue = "8") int limit,
            @RequestParam(required = false) String timeSlot) {
        List<ProductResponse> products = productService.getBestSellers(limit, timeSlot);
        return ResponseEntity.ok(ApiResponse.ok("Lấy danh sách món bán chạy thành công", products));
    }

    @PatchMapping("/{id}/sold-count")
    @Operation(summary = "Cộng dồn lượt bán và trừ tồn kho khi đặt đơn thành công (nội bộ)")
    public ResponseEntity<ApiResponse<ProductResponse>> incrementSoldCount(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") long quantity) {
        ProductResponse updated = productService.incrementSoldCount(id, quantity);
        return ResponseEntity.ok(ApiResponse.ok("Cập nhật số lượt bán và tồn kho thành công", updated));
    }

    @PatchMapping("/{id}/restore-stock")
    @Operation(summary = "Hoàn lại số lượng có sẵn khi đơn hàng bị hủy (nội bộ)")
    public ResponseEntity<ApiResponse<ProductResponse>> restoreStock(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") long quantity) {
        ProductResponse updated = productService.restoreStockOnCancel(id, quantity);
        return ResponseEntity.ok(ApiResponse.ok("Hoàn lại số lượng có sẵn thành công", updated));
    }
}
