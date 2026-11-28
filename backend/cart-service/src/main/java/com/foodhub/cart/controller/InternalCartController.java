package com.foodhub.cart.controller;

import com.foodhub.cart.dto.ApiResponse;
import com.foodhub.cart.dto.CartResponse;
import com.foodhub.cart.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * API nội bộ chỉ dùng cho Order Service trong mạng Docker.
 * KHÔNG định tuyến qua API Gateway.
 */
@RestController
@RequestMapping("/internal/cart")
@Tag(name = "internal-cart-controller", description = "API nội bộ lấy và xóa giỏ hàng cho Order Service")
public class InternalCartController {

    private final CartService cartService;

    public InternalCartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping("/{userId}")
    @Operation(summary = "Lấy giỏ hàng của người dùng theo User ID (nội bộ)")
    public ResponseEntity<ApiResponse<CartResponse>> getUserCart(@PathVariable Long userId) {
        CartResponse cart = cartService.getCart(userId);
        return ResponseEntity.ok(ApiResponse.ok("Lấy giỏ hàng nội bộ thành công", cart));
    }

    @DeleteMapping("/{userId}")
    @Operation(summary = "Xóa sạch giỏ hàng của người dùng sau khi đặt đơn thành công (nội bộ)")
    public ResponseEntity<ApiResponse<Void>> clearUserCart(@PathVariable Long userId) {
        cartService.clearCart(userId);
        return ResponseEntity.ok(ApiResponse.ok("Đã xóa giỏ hàng nội bộ thành công"));
    }
}
