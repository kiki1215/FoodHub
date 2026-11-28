package com.foodhub.menu.dto;

import java.util.List;
import java.util.Map;

public class ProductReviewSummaryResponse {

    private Long productId;
    private Double averageRating;
    private Long totalReviews;
    private Map<Integer, Long> ratingCounts;
    private List<ProductReviewResponse> reviews;

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public Double getAverageRating() {
        return averageRating;
    }

    public void setAverageRating(Double averageRating) {
        this.averageRating = averageRating;
    }

    public Long getTotalReviews() {
        return totalReviews;
    }

    public void setTotalReviews(Long totalReviews) {
        this.totalReviews = totalReviews;
    }

    public Map<Integer, Long> getRatingCounts() {
        return ratingCounts;
    }

    public void setRatingCounts(Map<Integer, Long> ratingCounts) {
        this.ratingCounts = ratingCounts;
    }

    public List<ProductReviewResponse> getReviews() {
        return reviews;
    }

    public void setReviews(List<ProductReviewResponse> reviews) {
        this.reviews = reviews;
    }
}
