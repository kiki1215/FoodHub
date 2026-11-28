package com.foodhub.menu.service;

import com.foodhub.menu.dto.CreateReviewRequest;
import com.foodhub.menu.dto.ProductReviewResponse;
import com.foodhub.menu.dto.ProductReviewSummaryResponse;
import com.foodhub.menu.entity.Product;
import com.foodhub.menu.entity.ProductReview;
import com.foodhub.menu.exception.AppException;
import com.foodhub.menu.repository.ProductRepository;
import com.foodhub.menu.repository.ProductReviewRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ProductReviewService {

    private final ProductRepository productRepository;
    private final ProductReviewRepository reviewRepository;

    public ProductReviewService(ProductRepository productRepository,
                                ProductReviewRepository reviewRepository) {
        this.productRepository = productRepository;
        this.reviewRepository = reviewRepository;
    }

    @Transactional(readOnly = true)
    public ProductReviewSummaryResponse getReviewsForProduct(Long productId) {
        if (!productRepository.existsById(productId)) {
            throw new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy món ăn");
        }

        List<ProductReview> reviews = reviewRepository.findByProductIdOrderByUpdatedAtDesc(productId);
        return buildSummary(productId, reviews);
    }

    @Transactional
    public ProductReviewSummaryResponse createOrUpdateReview(Long productId,
                                                             Long currentUserId,
                                                             CreateReviewRequest request) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy món ăn"));

        ProductReview review = reviewRepository.findByProductIdAndUserId(productId, currentUserId)
                .orElseGet(() -> {
                    ProductReview fresh = new ProductReview();
                    fresh.setProductId(productId);
                    fresh.setUserId(currentUserId);
                    return fresh;
                });

        String displayName = (request.getUserName() != null && !request.getUserName().isBlank())
                ? request.getUserName().trim()
                : "Khách hàng FOODHUB";

        review.setUserName(displayName);
        if (request.getUserAvatar() != null && !request.getUserAvatar().isBlank()) {
            review.setUserAvatar(request.getUserAvatar().trim());
        } else {
            review.setUserAvatar(null);
        }
        review.setRating(request.getRating());
        review.setComment(request.getComment().trim());
        reviewRepository.save(review);

        return recalculateAndBuildSummary(product);
    }

    @Transactional
    public ProductReviewSummaryResponse deleteReview(Long productId,
                                                     Long reviewId,
                                                     Long currentUserId,
                                                     String currentUserRole) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy món ăn"));

        ProductReview review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy đánh giá"));

        if (!review.getProductId().equals(productId)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Đánh giá không thuộc món ăn này");
        }

        boolean isOwner = review.getUserId().equals(currentUserId);
        boolean isAdmin = "ADMIN".equalsIgnoreCase(currentUserRole);
        if (!isOwner && !isAdmin) {
            throw new AppException(HttpStatus.FORBIDDEN, "Bạn không có quyền xóa đánh giá này");
        }

        reviewRepository.delete(review);
        return recalculateAndBuildSummary(product);
    }

    private ProductReviewSummaryResponse recalculateAndBuildSummary(Product product) {
        List<ProductReview> reviews = reviewRepository.findByProductIdOrderByUpdatedAtDesc(product.getId());
        ProductReviewSummaryResponse summary = buildSummary(product.getId(), reviews);

        product.setAverageRating(summary.getAverageRating());
        product.setReviewCount(summary.getTotalReviews());
        productRepository.save(product);

        return summary;
    }

    private ProductReviewSummaryResponse buildSummary(Long productId, List<ProductReview> reviews) {
        Map<Integer, Long> ratingCounts = new LinkedHashMap<>();
        for (int star = 5; star >= 1; star--) {
            ratingCounts.put(star, 0L);
        }

        long sum = 0L;
        for (ProductReview r : reviews) {
            int star = Math.max(1, Math.min(5, r.getRating() != null ? r.getRating() : 5));
            ratingCounts.put(star, ratingCounts.get(star) + 1L);
            sum += star;
        }

        long total = reviews.size();
        double avg = total == 0 ? 0.0 : Math.round((sum * 10.0) / total) / 10.0;

        ProductReviewSummaryResponse summary = new ProductReviewSummaryResponse();
        summary.setProductId(productId);
        summary.setAverageRating(avg);
        summary.setTotalReviews(total);
        summary.setRatingCounts(ratingCounts);
        summary.setReviews(reviews.stream().map(ProductReviewResponse::fromEntity).toList());
        return summary;
    }
}
