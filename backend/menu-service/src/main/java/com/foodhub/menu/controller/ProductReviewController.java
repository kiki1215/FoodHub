package com.foodhub.menu.controller;

import com.foodhub.menu.dto.ApiResponse;
import com.foodhub.menu.dto.CreateReviewRequest;
import com.foodhub.menu.dto.ProductReviewSummaryResponse;
import com.foodhub.menu.exception.AppException;
import com.foodhub.menu.service.ProductReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products/{productId}/reviews")
@Tag(name = "review-controller", description = "Đánh giá sao và bình luận sản phẩm của khách hàng")
public class ProductReviewController {

    private final ProductReviewService reviewService;

    public ProductReviewController(ProductReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping
    @Operation(summary = "Lấy danh sách đánh giá sao và bình luận của một món ăn")
    public ResponseEntity<ApiResponse<ProductReviewSummaryResponse>> getReviews(@PathVariable Long productId) {
        ProductReviewSummaryResponse summary = reviewService.getReviewsForProduct(productId);
        return ResponseEntity.ok(ApiResponse.ok("Lấy danh sách đánh giá thành công", summary));
    }

    @PostMapping
    @Operation(summary = "Gửi hoặc cập nhật đánh giá sao và bình luận cho món ăn (yêu cầu đăng nhập)")
    public ResponseEntity<ApiResponse<ProductReviewSummaryResponse>> submitReview(
            @PathVariable Long productId,
            @RequestHeader(value = "X-User-Id", required = false) Long currentUserId,
            @Valid @RequestBody CreateReviewRequest request) {
        if (currentUserId == null) {
            throw new AppException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập để đánh giá món ăn");
        }
        ProductReviewSummaryResponse summary = reviewService.createOrUpdateReview(productId, currentUserId, request);
        return ResponseEntity.ok(ApiResponse.ok("Gửi đánh giá món ăn thành công", summary));
    }

    @DeleteMapping("/{reviewId}")
    @Operation(summary = "Xóa đánh giá của chính mình hoặc xóa bởi quản trị viên")
    public ResponseEntity<ApiResponse<ProductReviewSummaryResponse>> deleteReview(
            @PathVariable Long productId,
            @PathVariable Long reviewId,
            @RequestHeader(value = "X-User-Id", required = false) Long currentUserId,
            @RequestHeader(value = "X-User-Role", required = false) String currentUserRole) {
        if (currentUserId == null) {
            throw new AppException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập để thực hiện thao tác này");
        }
        ProductReviewSummaryResponse summary = reviewService.deleteReview(
                productId, reviewId, currentUserId, currentUserRole);
        return ResponseEntity.ok(ApiResponse.ok("Đã xóa đánh giá thành công", summary));
    }
}
