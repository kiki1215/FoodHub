package com.foodhub.order.service;

import com.foodhub.order.dto.*;
import com.foodhub.order.entity.Order;
import com.foodhub.order.entity.OrderItem;
import com.foodhub.order.entity.OrderStatus;
import com.foodhub.order.entity.PaymentMethod;
import com.foodhub.order.exception.AppException;
import com.foodhub.order.repository.OrderRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private static final DateTimeFormatter CODE_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final OrderRepository orderRepository;
    private final CartClient cartClient;
    private final MenuClient menuClient;
    private final AiClient aiClient;

    public OrderService(
            OrderRepository orderRepository,
            CartClient cartClient,
            MenuClient menuClient,
            AiClient aiClient) {
        this.orderRepository = orderRepository;
        this.cartClient = cartClient;
        this.menuClient = menuClient;
        this.aiClient = aiClient;
    }

    public record CreateOrderResult(OrderResponse order, boolean replayed) {}

    private record CheckoutLineInput(Long productId, String fallbackName, BigDecimal expectedPrice, Integer quantity) {}

    public VoucherValidateResponse validateVoucher(String rawCode, BigDecimal subtotal) {
        if (rawCode == null || rawCode.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Vui lòng nhập mã khuyến mãi");
        }
        if (subtotal == null || subtotal.compareTo(BigDecimal.ZERO) <= 0) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Giỏ hàng cần có món ăn trước khi áp dụng mã giảm giá");
        }

        String code = rawCode.trim().toUpperCase();
        BigDecimal discount;
        String description;

        switch (code) {
            case "FOODHUB10" -> {
                // Giảm 10%, tối đa 30.000đ
                BigDecimal tenPercent = subtotal.multiply(BigDecimal.TEN)
                        .divide(BigDecimal.valueOf(100), 0, RoundingMode.FLOOR);
                discount = tenPercent.min(BigDecimal.valueOf(30000));
                description = "Giảm 10% (tối đa 30.000đ)";
            }
            case "GIAM15K" -> {
                if (subtotal.compareTo(BigDecimal.valueOf(80000)) < 0) {
                    throw new AppException(HttpStatus.BAD_REQUEST,
                            "Mã GIAM15K chỉ áp dụng cho đơn hàng từ 80.000đ trở lên");
                }
                discount = BigDecimal.valueOf(15000);
                description = "Giảm 15.000đ cho đơn từ 80.000đ";
            }
            case "GIAM30K" -> {
                if (subtotal.compareTo(BigDecimal.valueOf(150000)) < 0) {
                    throw new AppException(HttpStatus.BAD_REQUEST,
                            "Mã GIAM30K chỉ áp dụng cho đơn hàng từ 150.000đ trở lên");
                }
                discount = BigDecimal.valueOf(30000);
                description = "Giảm 30.000đ cho đơn từ 150.000đ";
            }
            case "CHAO2026" -> {
                if (subtotal.compareTo(BigDecimal.valueOf(100000)) < 0) {
                    throw new AppException(HttpStatus.BAD_REQUEST,
                            "Mã CHAO2026 chỉ áp dụng cho đơn hàng từ 100.000đ trở lên");
                }
                discount = BigDecimal.valueOf(20000);
                description = "Ưu đãi thành viên giảm 20.000đ";
            }
            default -> throw new AppException(HttpStatus.BAD_REQUEST,
                    "Mã khuyến mãi không tồn tại hoặc đã hết hiệu lực");
        }

        discount = discount.min(subtotal);
        BigDecimal finalAmount = subtotal.subtract(discount).max(BigDecimal.ZERO);
        return new VoucherValidateResponse(code, description, subtotal, discount, finalAmount);
    }

    @Transactional
    public CreateOrderResult createOrder(Long userId, String rawIdempotencyKey, CreateOrderRequest request) {
        String idempotencyKey = (rawIdempotencyKey != null && !rawIdempotencyKey.isBlank())
                ? rawIdempotencyKey.trim()
                : null;
        if (idempotencyKey != null && idempotencyKey.length() > 120) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Header Idempotency-Key tối đa 120 ký tự");
        }

        String requestHash = computeRequestHash(request);

        // Kiểm tra Idempotency-Key chống tạo đơn trùng
        if (idempotencyKey != null) {
            Optional<Order> existingOpt = orderRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
            if (existingOpt.isPresent()) {
                Order existing = existingOpt.get();
                if (Objects.equals(existing.getRequestHash(), requestHash)) {
                    return new CreateOrderResult(OrderResponse.fromEntity(existing), true);
                }
                throw new AppException(HttpStatus.CONFLICT,
                        "Idempotency-Key đã được sử dụng cho một yêu cầu đặt hàng khác");
            }
        }

        // Xác định nguồn món ăn: Đặt trực tiếp (Buy Now từ trang Chi tiết) HOẶC Đặt từ Giỏ hàng
        boolean isDirectBuyNow = request.getItems() != null && !request.getItems().isEmpty();
        List<CheckoutLineInput> lineInputs = new ArrayList<>();

        if (isDirectBuyNow) {
            for (CreateOrderRequest.DirectOrderItemRequest di : request.getItems()) {
                lineInputs.add(new CheckoutLineInput(
                        di.getProductId(),
                        "Món #" + di.getProductId(),
                        di.getExpectedUnitPrice(),
                        di.getQuantity()
                ));
            }
        } else {
            ExternalCartDto cart = cartClient.getUserCart(userId);
            if (cart.getItems() == null || cart.getItems().isEmpty()) {
                throw new AppException(HttpStatus.BAD_REQUEST,
                        "Giỏ hàng đang trống, vui lòng thêm món ăn trước khi đặt hàng");
            }
            for (ExternalCartDto.ExternalCartItemDto ci : cart.getItems()) {
                lineInputs.add(new CheckoutLineInput(
                        ci.getProductId(),
                        ci.getProductName(),
                        ci.getUnitPrice(),
                        ci.getQuantity()
                ));
            }
        }

        // Đối chiếu giá & trạng thái từng món từ Menu Service, tính lại tổng tiền tại Backend
        List<PriceChangeDetail> priceChanges = new ArrayList<>();
        List<OrderItem> orderItems = new ArrayList<>();
        BigDecimal subtotalAmount = BigDecimal.ZERO;

        for (CheckoutLineInput line : lineInputs) {
            if (line.quantity() == null || line.quantity() <= 0) {
                throw new AppException(HttpStatus.BAD_REQUEST, "Số lượng món đặt hàng không hợp lệ");
            }

            ExternalMenuProductDto latestProduct = menuClient.checkProduct(line.productId());
            if (!latestProduct.isExists()) {
                throw new AppException(HttpStatus.BAD_REQUEST,
                        "Món ăn '" + line.fallbackName() + "' không còn tồn tại trong thực đơn");
            }
            if (!latestProduct.isAvailable()) {
                throw new AppException(HttpStatus.BAD_REQUEST,
                        "Món ăn '" + latestProduct.getName() + "' hiện đã hết hàng hoặc ngừng kinh doanh");
            }
            if (latestProduct.getStockQuantity() != null && line.quantity() > latestProduct.getStockQuantity()) {
                throw new AppException(HttpStatus.BAD_REQUEST,
                        "Món ăn '" + latestProduct.getName() + "' hiện chỉ còn " + latestProduct.getStockQuantity() + " phần có sẵn");
            }

            BigDecimal currentPrice = latestProduct.getPrice();
            if (line.expectedPrice() != null && line.expectedPrice().compareTo(currentPrice) != 0) {
                priceChanges.add(new PriceChangeDetail(
                        latestProduct.getId(),
                        latestProduct.getName(),
                        line.expectedPrice(),
                        currentPrice
                ));
            }

            BigDecimal lineSubtotal = currentPrice.multiply(BigDecimal.valueOf(line.quantity()));
            subtotalAmount = subtotalAmount.add(lineSubtotal);

            OrderItem orderItem = new OrderItem();
            orderItem.setProductId(latestProduct.getId());
            orderItem.setProductName(latestProduct.getName());
            orderItem.setProductImageUrl(latestProduct.getImageUrl());
            orderItem.setUnitPrice(currentPrice);
            orderItem.setQuantity(line.quantity());
            orderItem.setSubtotal(lineSubtotal);
            orderItems.add(orderItem);
        }

        if (!priceChanges.isEmpty() && !Boolean.TRUE.equals(request.getConfirmPriceChange())) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "Giá của một số món ăn đã thay đổi. Vui lòng kiểm tra giá mới và xác nhận lại đơn hàng",
                    Map.of(
                            "priceChanges", priceChanges,
                            "newTotalAmount", subtotalAmount
                    )
            );
        }

        // Kiểm tra & tính khuyến mãi tại Backend (nếu có mã giảm giá)
        BigDecimal discountAmount = BigDecimal.ZERO;
        String appliedVoucherCode = null;
        if (request.getVoucherCode() != null && !request.getVoucherCode().isBlank()) {
            VoucherValidateResponse voucherRes = validateVoucher(request.getVoucherCode(), subtotalAmount);
            discountAmount = voucherRes.getDiscountAmount();
            appliedVoucherCode = voucherRes.getCode();
        }

        BigDecimal finalTotalAmount = subtotalAmount.subtract(discountAmount).max(BigDecimal.ZERO);

        // Lưu đơn hàng và snapshot món ăn trong order_db
        Order order = new Order();
        order.setOrderCode(generateOrderCode());
        order.setUserId(userId);
        order.setReceiverName(request.getReceiverName().trim());
        order.setReceiverPhone(request.getReceiverPhone().trim());
        order.setShippingAddress(request.getShippingAddress().trim());
        order.setNote(request.getNote() != null ? request.getNote().trim() : null);
        order.setPaymentMethod(request.getPaymentMethod() != null ? request.getPaymentMethod() : PaymentMethod.COD);
        order.setStatus(OrderStatus.PENDING);
        order.setSubtotalAmount(subtotalAmount);
        order.setDiscountAmount(discountAmount);
        order.setVoucherCode(appliedVoucherCode);
        order.setTotalAmount(finalTotalAmount);
        order.setIdempotencyKey(idempotencyKey);
        order.setRequestHash(requestHash);

        for (OrderItem item : orderItems) {
            order.addItem(item);
        }

        Order savedOrder;
        try {
            savedOrder = orderRepository.saveAndFlush(order);
        } catch (DataIntegrityViolationException ex) {
            if (idempotencyKey != null) {
                Optional<Order> concurrent = orderRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
                if (concurrent.isPresent()) {
                    Order existing = concurrent.get();
                    if (Objects.equals(existing.getRequestHash(), requestHash)) {
                        return new CreateOrderResult(OrderResponse.fromEntity(existing), true);
                    }
                    throw new AppException(HttpStatus.CONFLICT,
                            "Idempotency-Key đã được sử dụng cho một yêu cầu đặt hàng khác");
                }
            }
            throw new AppException(HttpStatus.CONFLICT, "Không thể tạo đơn hàng do xung đột dữ liệu, vui lòng thử lại");
        }

        // Chỉ xóa giỏ hàng khi đơn hàng được đặt từ Giỏ hàng (không xóa giỏ nếu khách bấm "Đặt hàng" mua lẻ trực tiếp)
        if (!isDirectBuyNow) {
            cartClient.clearUserCart(userId);
        }
        for (OrderItem item : savedOrder.getItems()) {
            menuClient.incrementSoldCount(item.getProductId(), item.getQuantity());
        }
        aiClient.recordPurchaseInteractions(userId, savedOrder.getItems());

        return new CreateOrderResult(OrderResponse.fromEntity(savedOrder), false);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getMyOrders(Long userId, OrderStatus status) {
        List<Order> orders = (status != null)
                ? orderRepository.findByUserIdAndStatusOrderByCreatedAtDesc(userId, status)
                : orderRepository.findByUserIdOrderByCreatedAtDesc(userId);
        return orders.stream().map(OrderResponse::fromEntity).toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderDetailForUser(Long orderId, Long currentUserId, String currentUserRole) {
        Order order = findOrThrow(orderId);
        boolean isAdmin = "ADMIN".equalsIgnoreCase(currentUserRole);
        if (!isAdmin && !order.getUserId().equals(currentUserId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "Bạn không có quyền xem đơn hàng của người dùng khác");
        }
        return OrderResponse.fromEntity(order);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> searchAdminOrders(
            String orderCode,
            OrderStatus status,
            Boolean cancelRequested,
            int page,
            int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Pageable pageable = PageRequest.of(safePage, safeSize);
        String trimmedCode = orderCode != null ? orderCode.trim() : "";

        Page<OrderResponse> result = orderRepository
                .searchAdminOrders(trimmedCode, status, cancelRequested, pageable)
                .map(OrderResponse::fromEntity);
        return PageResponse.fromPage(result);
    }

    @Transactional(readOnly = true)
    public OrderResponse getAdminOrderDetail(Long orderId) {
        return OrderResponse.fromEntity(findOrThrow(orderId));
    }

    @Transactional
    public OrderResponse cancelMyPendingOrder(Long orderId, Long currentUserId, String cancelReason) {
        Order order = findOrThrow(orderId);
        if (!order.getUserId().equals(currentUserId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "Bạn không có quyền gửi yêu cầu hủy cho đơn hàng của người khác");
        }
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new AppException(HttpStatus.BAD_REQUEST,
                    "Chỉ có thể gửi yêu cầu hủy khi đơn hàng chưa được xác nhận (trạng thái Chờ xác nhận)");
        }
        if (Boolean.TRUE.equals(order.getCancelRequested())) {
            throw new AppException(HttpStatus.BAD_REQUEST,
                    "Đơn hàng này đã gửi yêu cầu hủy và đang chờ quản trị viên xác nhận");
        }

        // Ghi nhận yêu cầu hủy để chờ Quản trị viên xác nhận (KHÔNG tự chuyển sang CANCELLED ngay)
        order.setCancelRequested(true);
        order.setCancelRejected(false);
        order.setCancelRequestedAt(LocalDateTime.now());
        String resolvedReason = (cancelReason != null && !cancelReason.isBlank())
                ? cancelReason.trim()
                : "Khách hàng gửi yêu cầu hủy đơn";
        order.setCancelReason(resolvedReason.length() > 300 ? resolvedReason.substring(0, 300) : resolvedReason);

        Order saved = orderRepository.save(order);
        return OrderResponse.fromEntity(saved);
    }

    @Transactional
    public OrderResponse handleAdminCancelRequest(Long orderId, boolean approve) {
        Order order = findOrThrow(orderId);
        if (!Boolean.TRUE.equals(order.getCancelRequested())) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Đơn hàng này hiện không có yêu cầu hủy chờ duyệt");
        }

        if (approve) {
            if (!order.getStatus().canTransitionTo(OrderStatus.CANCELLED)) {
                throw new AppException(HttpStatus.BAD_REQUEST,
                        "Không thể hủy đơn hàng ở trạng thái hiện tại (" + order.getStatus() + ")");
            }
            order.setStatus(OrderStatus.CANCELLED);
            order.setCancelRequested(false);
            order.setCancelRejected(false);
            if (order.getCancelReason() != null && !order.getCancelReason().isBlank()) {
                String prefix = (order.getNote() != null && !order.getNote().isBlank())
                        ? order.getNote().trim() + " | "
                        : "";
                String combined = prefix + "Khách yêu cầu hủy (Admin đã duyệt): " + order.getCancelReason();
                order.setNote(combined.length() > 500 ? combined.substring(0, 500) : combined);
            }

            Order saved = orderRepository.save(order);
            for (OrderItem item : saved.getItems()) {
                menuClient.restoreStock(item.getProductId(), item.getQuantity());
            }
            return OrderResponse.fromEntity(saved);
        } else {
            order.setCancelRequested(false);
            order.setCancelRejected(true);
            Order saved = orderRepository.save(order);
            return OrderResponse.fromEntity(saved);
        }
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long orderId, OrderStatus newStatus) {
        Order order = findOrThrow(orderId);
        OrderStatus currentStatus = order.getStatus();

        if (!currentStatus.canTransitionTo(newStatus)) {
            throw new AppException(HttpStatus.BAD_REQUEST,
                    "Không thể chuyển trạng thái đơn hàng từ " + currentStatus + " sang " + newStatus);
        }

        boolean wasCancelRequested = Boolean.TRUE.equals(order.getCancelRequested());
        order.setStatus(newStatus);
        order.setCancelRequested(false);
        if (wasCancelRequested && newStatus != OrderStatus.CANCELLED) {
            order.setCancelRejected(true);
        }

        Order saved = orderRepository.save(order);
        if (newStatus == OrderStatus.CANCELLED && currentStatus != OrderStatus.CANCELLED) {
            for (OrderItem item : saved.getItems()) {
                menuClient.restoreStock(item.getProductId(), item.getQuantity());
            }
        }
        return OrderResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public OrderStatsResponse getOrderStats(Integer year, Integer month, int topLimit) {
        OrderStatsResponse stats = new OrderStatsResponse();
        stats.setTotalOrders(orderRepository.count());
        stats.setCompletedRevenue(orderRepository.sumTotalAmountByStatus(OrderStatus.COMPLETED));

        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (OrderStatus status : OrderStatus.values()) {
            byStatus.put(status.name(), orderRepository.countByStatus(status));
        }
        stats.setOrdersByStatus(byStatus);

        int safeTopLimit = Math.min(Math.max(topLimit, 1), 20);
        int safeYear = year != null ? year : 0;
        int safeMonth = month != null ? month : 0;
        List<Object[]> rawTop = orderRepository.findTopSellingProducts(
                OrderStatus.COMPLETED, safeYear, safeMonth, PageRequest.of(0, safeTopLimit));
        List<OrderStatsResponse.TopSellingProductDto> topProducts = rawTop.stream()
                .map(row -> new OrderStatsResponse.TopSellingProductDto(
                        ((Number) row[0]).longValue(),
                        (String) row[1],
                        ((Number) row[2]).longValue(),
                        (BigDecimal) row[3]
                ))
                .toList();
        stats.setTopSellingProducts(topProducts);

        return stats;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> checkUserUnfinishedOrders(Long userId) {
        long count = orderRepository.countByUserIdAndStatusIn(userId, OrderStatus.UNFINISHED_STATUSES);
        return Map.of(
                "userId", userId,
                "hasUnfinishedOrders", count > 0,
                "unfinishedOrderCount", count
        );
    }

    private Order findOrThrow(Long orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy đơn hàng"));
    }

    private String generateOrderCode() {
        String datePart = LocalDateTime.now().format(CODE_DATE_FMT);
        String randPart = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        return "FH-" + datePart + "-" + randPart;
    }

    private String computeRequestHash(CreateOrderRequest req) {
        String directItemsSig = (req.getItems() == null || req.getItems().isEmpty())
                ? "CART"
                : req.getItems().stream()
                    .map(i -> i.getProductId() + ":" + i.getQuantity())
                    .collect(Collectors.joining(","));

        String canonical = String.join("|",
                safeTrim(req.getReceiverName()),
                safeTrim(req.getReceiverPhone()),
                safeTrim(req.getShippingAddress()),
                safeTrim(req.getNote()),
                req.getPaymentMethod() != null ? req.getPaymentMethod().name() : PaymentMethod.COD.name(),
                String.valueOf(Boolean.TRUE.equals(req.getConfirmPriceChange())),
                safeTrim(req.getVoucherCode()).toUpperCase(),
                directItemsSig
        );
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    private String safeTrim(String s) {
        return s == null ? "" : s.trim();
    }
}
