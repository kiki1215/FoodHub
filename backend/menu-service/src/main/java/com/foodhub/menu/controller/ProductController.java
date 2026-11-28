package com.foodhub.menu.controller;

import com.foodhub.menu.dto.ApiResponse;
import com.foodhub.menu.dto.PageResponse;
import com.foodhub.menu.dto.ProductResponse;
import com.foodhub.menu.entity.ProductStatus;
import com.foodhub.menu.service.FileStorageService;
import com.foodhub.menu.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/products")
@Tag(name = "product-controller", description = "Tra cứu thực đơn, tìm kiếm, món bán chạy và chi tiết món ăn")
public class ProductController {

    private final ProductService productService;
    private final FileStorageService fileStorageService;

    public ProductController(ProductService productService, FileStorageService fileStorageService) {
        this.productService = productService;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping
    @Operation(summary = "Lấy danh sách món ăn có tìm kiếm theo tên, lọc danh mục, trạng thái và phân trang")
    public ResponseEntity<ApiResponse<PageResponse<ProductResponse>>> listProducts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) ProductStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {

        PageResponse<ProductResponse> products = productService.searchProducts(
                keyword, categoryId, status, page, size, sortBy, sortDir);
        return ResponseEntity.ok(ApiResponse.ok("Lấy danh sách món ăn thành công", products));
    }

    @GetMapping("/best-sellers")
    @Operation(summary = "Lấy danh sách món ăn bán chạy (hỗ trợ lọc theo khung giờ ăn)")
    public ResponseEntity<ApiResponse<List<ProductResponse>>> getBestSellers(
            @RequestParam(defaultValue = "8") int limit,
            @RequestParam(required = false) String timeSlot) {
        List<ProductResponse> bestSellers = productService.getBestSellers(limit, timeSlot);
        return ResponseEntity.ok(ApiResponse.ok("Lấy danh sách món bán chạy thành công", bestSellers));
    }

    @GetMapping("/by-ids")
    @Operation(summary = "Lấy thông tin chi tiết nhiều món ăn theo danh sách ID (phục vụ hiển thị kết quả AI)")
    public ResponseEntity<ApiResponse<List<ProductResponse>>> getProductsByIds(
            @RequestParam(required = false) List<Long> ids) {
        List<ProductResponse> products = productService.getProductsByIds(ids);
        return ResponseEntity.ok(ApiResponse.ok("Lấy thông tin danh sách món ăn thành công", products));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem thông tin chi tiết một món ăn theo ID")
    public ResponseEntity<ApiResponse<ProductResponse>> getProduct(@PathVariable Long id) {
        ProductResponse product = productService.getProductById(id);
        return ResponseEntity.ok(ApiResponse.ok("Lấy chi tiết món ăn thành công", product));
    }

    @GetMapping("/images/{fileName:.+}")
    @Operation(summary = "Phục vụ tệp hình ảnh món ăn tĩnh đã tải lên")
    public ResponseEntity<Resource> serveImage(@PathVariable String fileName) {
        Resource resource = fileStorageService.loadImageAsResource(fileName);
        String contentType = fileStorageService.detectContentType(fileName);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .cacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePublic())
                .body(resource);
    }
}
