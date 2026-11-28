package com.foodhub.cart.controller;

import com.foodhub.cart.dto.AddCartItemRequest;
import com.foodhub.cart.dto.ApiResponse;
import com.foodhub.cart.dto.CartResponse;
import com.foodhub.cart.dto.UpdateCartItemRequest;
import com.foodhub.cart.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
@Tag(name = "cart-controller", description = "Quản lý giỏ hàng cá nhân của khách hàng")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    @Operation(summary = "Xem giỏ hàng hiện tại của khách hàng đang đăng nhập")
    public ResponseEntity<ApiResponse<CartResponse>> getMyCart(
            @RequestHeader("X-User-Id") Long currentUserId) {
        CartResponse cart = cartService.getCart(currentUserId);
        return ResponseEntity.ok(ApiResponse.ok("Lấy thông tin giỏ hàng thành công", cart));
    }

    @PostMapping("/items")
    @Operation(summary = "Thêm món ăn vào giỏ hàng (tự động đối chiếu giá và tồn kho)")
    public ResponseEntity<ApiResponse<CartResponse>> addItem(
            @RequestHeader("X-User-Id") Long currentUserId,
            @Valid @RequestBody AddCartItemRequest request) {
        CartResponse cart = cartService.addItem(currentUserId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Thêm món vào giỏ hàng thành công", cart));
    }

    @PutMapping("/items/{productId}")
    @Operation(summary = "Cập nhật trực tiếp số lượng của một món ăn trong giỏ")
    public ResponseEntity<ApiResponse<CartResponse>> updateItem(
            @RequestHeader("X-User-Id") Long currentUserId,
            @PathVariable Long productId,
            @Valid @RequestBody UpdateCartItemRequest request) {
        CartResponse cart = cartService.updateItemQuantity(currentUserId, productId, request.getQuantity());
        return ResponseEntity.ok(ApiResponse.ok("Cập nhật số lượng món thành công", cart));
    }

    @PatchMapping("/items/{productId}/increase")
    @Operation(summary = "Tăng số lượng của một món trong giỏ thêm 1")
    public ResponseEntity<ApiResponse<CartResponse>> increaseItem(
            @RequestHeader("X-User-Id") Long currentUserId,
            @PathVariable Long productId) {
        CartResponse cart = cartService.adjustItemQuantity(currentUserId, productId, 1);
        return ResponseEntity.ok(ApiResponse.ok("Tăng số lượng món thành công", cart));
    }

    @PatchMapping("/items/{productId}/decrease")
    @Operation(summary = "Giảm số lượng của một món trong giỏ đi 1")
    public ResponseEntity<ApiResponse<CartResponse>> decreaseItem(
            @RequestHeader("X-User-Id") Long currentUserId,
            @PathVariable Long productId) {
        CartResponse cart = cartService.adjustItemQuantity(currentUserId, productId, -1);
        return ResponseEntity.ok(ApiResponse.ok("Giảm số lượng món thành công", cart));
    }

    @DeleteMapping("/items/{productId}")
    @Operation(summary = "Xóa một món ăn khỏi giỏ hàng")
    public ResponseEntity<ApiResponse<CartResponse>> removeItem(
            @RequestHeader("X-User-Id") Long currentUserId,
            @PathVariable Long productId) {
        CartResponse cart = cartService.removeItem(currentUserId, productId);
        return ResponseEntity.ok(ApiResponse.ok("Xóa món khỏi giỏ hàng thành công", cart));
    }

    @DeleteMapping
    @Operation(summary = "Xóa toàn bộ món ăn trong giỏ hàng hiện tại")
    public ResponseEntity<ApiResponse<CartResponse>> clearCart(
            @RequestHeader("X-User-Id") Long currentUserId) {
        CartResponse cart = cartService.clearCart(currentUserId);
        return ResponseEntity.ok(ApiResponse.ok("Đã xóa toàn bộ giỏ hàng", cart));
    }
}
