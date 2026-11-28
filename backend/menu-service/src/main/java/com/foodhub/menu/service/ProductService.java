package com.foodhub.menu.service;

import com.foodhub.menu.dto.*;
import com.foodhub.menu.entity.Category;
import com.foodhub.menu.entity.Product;
import com.foodhub.menu.entity.ProductStatus;
import com.foodhub.menu.exception.AppException;
import com.foodhub.menu.repository.ProductRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.List;
import java.util.Set;

@Service
public class ProductService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "name", "price", "soldCount", "createdAt", "updatedAt");
    private static final Set<String> VALID_TIME_SLOTS = Set.of("MORNING", "LUNCH", "AFTERNOON", "DINNER", "ALL_DAY");

    private final ProductRepository productRepository;
    private final CategoryService categoryService;

    public ProductService(ProductRepository productRepository, CategoryService categoryService) {
        this.productRepository = productRepository;
        this.categoryService = categoryService;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> searchProducts(
            String keyword,
            Long categoryId,
            ProductStatus status,
            int page,
            int size,
            String sortBy,
            String sortDir) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        String safeSortBy = (sortBy != null && ALLOWED_SORT_FIELDS.contains(sortBy)) ? sortBy : "createdAt";
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;

        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(direction, safeSortBy));
        String trimmedKeyword = keyword != null ? keyword.trim() : null;

        Page<ProductResponse> resultPage = productRepository
                .searchProducts(trimmedKeyword, categoryId, status, pageable)
                .map(ProductResponse::fromEntity);

        return PageResponse.fromPage(resultPage);
    }

    @Transactional(readOnly = true)
    public ProductResponse getProductById(Long id) {
        Product product = productRepository.findWithCategoryById(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy món ăn"));
        return ProductResponse.fromEntity(product);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> getBestSellers(int limit, String timeSlot) {
        int safeLimit = Math.min(Math.max(limit, 1), 20);
        Pageable pageable = PageRequest.of(0, safeLimit);

        List<Product> products;
        if (timeSlot != null && !timeSlot.isBlank()) {
            String resolvedSlot = resolveTimeSlot(timeSlot.trim());
            products = productRepository.findBestSellersByTimeSlot(ProductStatus.AVAILABLE, resolvedSlot, pageable);
        } else {
            products = productRepository.findBestSellers(ProductStatus.AVAILABLE, pageable);
        }

        return products.stream().map(ProductResponse::fromEntity).toList();
    }

    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        Category category = categoryService.findOrThrow(request.getCategoryId());

        Product product = new Product();
        product.setName(request.getName().trim());
        product.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        product.setPrice(request.getPrice());
        product.setImageUrl(request.getImageUrl() != null ? request.getImageUrl().trim() : null);
        product.setCategory(category);
        int stock = request.getStockQuantity() != null ? Math.max(0, request.getStockQuantity()) : 50;
        product.setStockQuantity(stock);

        ProductStatus targetStatus = request.getStatus() != null ? request.getStatus() : ProductStatus.AVAILABLE;
        if (stock == 0 && targetStatus == ProductStatus.AVAILABLE) {
            targetStatus = ProductStatus.OUT_OF_STOCK;
        }
        product.setStatus(targetStatus);
        product.setMealTimeTag(normalizeMealTimeTag(request.getMealTimeTag()));
        product.setSoldCount(0L);

        Product saved = productRepository.save(product);
        return ProductResponse.fromEntity(saved);
    }

    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        Product product = productRepository.findWithCategoryById(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy món ăn"));
        Category category = categoryService.findOrThrow(request.getCategoryId());

        product.setName(request.getName().trim());
        if (request.getDescription() != null) {
            product.setDescription(request.getDescription().trim());
        }
        product.setPrice(request.getPrice());
        if (request.getImageUrl() != null) {
            product.setImageUrl(request.getImageUrl().trim());
        }
        product.setCategory(category);
        if (request.getStockQuantity() != null) {
            int stock = Math.max(0, request.getStockQuantity());
            product.setStockQuantity(stock);
        }
        if (request.getStatus() != null) {
            int currentStock = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
            if (currentStock == 0 && request.getStatus() == ProductStatus.AVAILABLE) {
                product.setStatus(ProductStatus.OUT_OF_STOCK);
            } else {
                product.setStatus(request.getStatus());
            }
        }
        if (request.getMealTimeTag() != null && !request.getMealTimeTag().isBlank()) {
            product.setMealTimeTag(normalizeMealTimeTag(request.getMealTimeTag()));
        }

        Product updated = productRepository.save(product);
        return ProductResponse.fromEntity(updated);
    }

    @Transactional
    public ProductResponse updateProductStatus(Long id, ProductStatus status) {
        Product product = productRepository.findWithCategoryById(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy món ăn"));
        int currentStock = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
        if (status == ProductStatus.AVAILABLE && currentStock <= 0) {
            throw new AppException(HttpStatus.BAD_REQUEST,
                    "Món ăn hiện có số lượng bằng 0, vui lòng chỉnh sửa bổ sung số lượng có sẵn trước khi mở bán");
        }
        product.setStatus(status);
        return ProductResponse.fromEntity(productRepository.save(product));
    }

    @Transactional
    public void deleteProduct(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy món ăn"));
        productRepository.delete(product);
    }

    // ==================== INTERNAL SERVICE-TO-SERVICE METHODS ====================

    @Transactional(readOnly = true)
    public ProductCheckResponse checkProduct(Long id) {
        return productRepository.findWithCategoryById(id)
                .map(ProductCheckResponse::fromEntity)
                .orElseGet(() -> ProductCheckResponse.notFound(id));
    }

    @Transactional(readOnly = true)
    public boolean existsById(Long id) {
        return productRepository.existsById(id);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> getProductsByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<Long> safeIds = ids.stream()
                .filter(java.util.Objects::nonNull)
                .distinct()
                .limit(50)
                .toList();
        if (safeIds.isEmpty()) {
            return List.of();
        }
        java.util.Map<Long, ProductResponse> map = productRepository.findAllByIdIn(safeIds)
                .stream()
                .map(ProductResponse::fromEntity)
                .collect(java.util.stream.Collectors.toMap(ProductResponse::getId, p -> p));
        return safeIds.stream()
                .map(map::get)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    @Transactional
    public ProductResponse incrementSoldCount(Long id, long quantity) {
        if (quantity <= 0) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Số lượng tăng lượt bán phải lớn hơn 0");
        }
        Product product = productRepository.findWithCategoryById(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy món ăn"));

        int currentStock = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
        int newStock = (int) Math.max(0, currentStock - quantity);
        product.setStockQuantity(newStock);
        if (newStock == 0 && product.getStatus() == ProductStatus.AVAILABLE) {
            product.setStatus(ProductStatus.OUT_OF_STOCK);
        }

        long currentSold = product.getSoldCount() != null ? product.getSoldCount() : 0L;
        product.setSoldCount(currentSold + quantity);
        return ProductResponse.fromEntity(productRepository.save(product));
    }

    @Transactional
    public ProductResponse restoreStockOnCancel(Long id, long quantity) {
        if (quantity <= 0) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Số lượng hoàn kho phải lớn hơn 0");
        }
        Product product = productRepository.findWithCategoryById(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy món ăn"));

        int currentStock = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
        int newStock = (int) Math.min(100000L, currentStock + quantity);
        product.setStockQuantity(newStock);
        if (newStock > 0 && product.getStatus() == ProductStatus.OUT_OF_STOCK) {
            product.setStatus(ProductStatus.AVAILABLE);
        }

        long currentSold = product.getSoldCount() != null ? product.getSoldCount() : 0L;
        product.setSoldCount(Math.max(0L, currentSold - quantity));
        return ProductResponse.fromEntity(productRepository.save(product));
    }

    @Transactional(readOnly = true)
    public java.util.Map<String, Object> getMenuStats() {
        long totalProducts = productRepository.count();
        long availableProducts = productRepository.countByStatus(ProductStatus.AVAILABLE);
        long outOfStockProducts = productRepository.countByStatus(ProductStatus.OUT_OF_STOCK);
        long stoppedProducts = productRepository.countByStatus(ProductStatus.STOPPED);

        java.util.Map<String, Object> stats = new java.util.LinkedHashMap<>();
        stats.put("totalProducts", totalProducts);
        stats.put("availableProducts", availableProducts);
        stats.put("outOfStockProducts", outOfStockProducts);
        stats.put("stoppedProducts", stoppedProducts);
        stats.put("totalCategories", categoryService.searchCategories(null).size());
        return stats;
    }

    private String resolveTimeSlot(String rawTimeSlot) {
        String upper = rawTimeSlot.toUpperCase();
        if ("CURRENT".equals(upper)) {
            int hour = LocalTime.now().getHour();
            if (hour >= 5 && hour < 11) {
                return "MORNING";
            } else if (hour >= 11 && hour < 14) {
                return "LUNCH";
            } else if (hour >= 14 && hour < 18) {
                return "AFTERNOON";
            } else {
                return "DINNER";
            }
        }
        return VALID_TIME_SLOTS.contains(upper) ? upper : "ALL_DAY";
    }

    private String normalizeMealTimeTag(String tag) {
        if (tag == null || tag.isBlank()) {
            return "ALL_DAY";
        }
        String upper = tag.trim().toUpperCase();
        return VALID_TIME_SLOTS.contains(upper) ? upper : "ALL_DAY";
    }
}
