package com.ebike.service.manager.impl;

import com.ebike.model.entity.auth.Role;
import com.ebike.model.entity.auth.User;
import com.ebike.repository.auth.UserRepository;
import com.ebike.config.CacheNames;
import com.ebike.dto.manager.request.ManagerPaymentConfirmationRequest;
import com.ebike.dto.manager.request.ManagerProductStockUpdateRequest;
import com.ebike.dto.manager.request.ManagerShipmentUpdateRequest;
import com.ebike.dto.manager.response.ManagerCustomerResponse;
import com.ebike.dto.manager.response.ManagerDashboardResponse;
import com.ebike.dto.manager.response.ManagerPaymentResponse;
import com.ebike.dto.manager.response.ManagerRevenuePeriodPointResponse;
import com.ebike.dto.manager.response.ManagerRevenueReportResponse;
import com.ebike.dto.manager.response.ManagerTopProductResponse;
import com.ebike.service.admin.AuditLogService;
import com.ebike.service.manager.ManagerService;
import com.ebike.dto.order.response.OrderResponse;
import com.ebike.model.entity.installment.InstallmentApplication;
import com.ebike.model.entity.order.Order;
import com.ebike.model.entity.order.OrderItem;
import com.ebike.model.entity.order.OrderStatus;
import com.ebike.model.entity.order.Payment;
import com.ebike.model.entity.order.PaymentMethod;
import com.ebike.model.entity.order.PaymentStatus;
import com.ebike.model.entity.order.Shipment;
import com.ebike.model.entity.order.ShipmentStatus;
import com.ebike.repository.installment.InstallmentApplicationRepository;
import com.ebike.repository.order.OrderRepository;
import com.ebike.repository.order.PaymentRepository;
import com.ebike.service.installment.InstallmentRules;
import com.ebike.util.order.VnPayUtil;
import com.ebike.dto.product.response.ProductSummaryDto;
import com.ebike.model.entity.product.Product;
import com.ebike.model.entity.product.ProductVariant;
import com.ebike.repository.product.ProductRepository;
import com.ebike.service.product.ProductService;
import com.ebike.service.stock.StockAlertRules;
import com.ebike.service.stock.StockAlertService;
import com.ebike.service.stock.StockLedger;
import com.ebike.service.stock.StockRules;
import com.ebike.model.entity.stock.StockMovementReason;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ManagerServiceImpl implements ManagerService {


    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final String ROLE_CUSTOMER = "CUSTOMER";

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductService productService;
    private final AuditLogService auditLog;
    private final StockAlertService stockAlerts;
    private final InstallmentApplicationRepository installments;
    // how long an approved instalment application waits for its down payment (the expiry job reads the same setting)
    private final Duration downPaymentHold;
    private final StockLedger stockLedger;
    private final com.ebike.service.order.OrderService orderService;

    public ManagerServiceImpl(
        OrderRepository orderRepository,
        PaymentRepository paymentRepository,
        UserRepository userRepository,
        ProductRepository productRepository,
        ProductService productService,
        AuditLogService auditLog,
        StockAlertService stockAlerts,
        InstallmentApplicationRepository installments,
        @Value("${app.order.installment-down-payment-hold:PT72H}") Duration downPaymentHold,
        StockLedger stockLedger,
        com.ebike.service.order.OrderService orderService
    ) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.productService = productService;
        this.auditLog = auditLog;
        this.stockAlerts = stockAlerts;
        this.installments = installments;
        this.downPaymentHold = downPaymentHold;
        this.stockLedger = stockLedger;
        this.orderService = orderService;
    }

    @Override
    @Transactional(readOnly = true)
    public ManagerDashboardResponse getDashboard() {
        List<Order> orders = orderRepository.findAll();
        LocalDate today = LocalDate.now();
        LocalDate weekStart = today.minusDays(6);
        LocalDate monthStart = today.withDayOfMonth(1);

        long totalOrders = orders.size();
        long pendingOrders = orders.stream()
            .filter(order -> order.getStatus() == OrderStatus.PENDING)
            .count();
        long unpaidPayLaterOrders = orders.stream()
            .map(Order::getPayment)
            .filter(payment -> payment != null)
            .filter(payment -> payment.getPaymentMethod() == PaymentMethod.PAY_LATER)
            .filter(payment -> payment.getPaymentStatus() == PaymentStatus.PENDING)
            .count();

        BigDecimal todayRevenue = sumRevenueWithin(orders, today, today);
        BigDecimal weekRevenue = sumRevenueWithin(orders, weekStart, today);
        BigDecimal monthRevenue = sumRevenueWithin(orders, monthStart, today);
        List<OrderResponse> recentOrders = orders.stream()
            .sorted(Comparator.comparing(Order::getCreatedAt).reversed())
            .limit(5)
            .map(this::toOrderResponse)
            .toList();

        return new ManagerDashboardResponse(
            totalOrders,
            pendingOrders,
            unpaidPayLaterOrders,
            installments.countAwaitingDownPayment(),
            todayRevenue,
            weekRevenue,
            monthRevenue,
            recentOrders
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<ManagerPaymentResponse> getPayments(String paymentStatus, String paymentMethod, String search) {
        List<Payment> shown = paymentRepository.findAll().stream()
            .filter(payment -> matchesPaymentStatus(payment, paymentStatus))
            .filter(payment -> matchesPaymentMethod(payment, paymentMethod))
            .filter(payment -> matchesPaymentSearch(payment, search))
            .sorted(Comparator.comparing((Payment payment) -> payment.getOrder().getCreatedAt()).reversed())
            .toList();
        // one query for the applications of the instalment payments shown, not one per row
        List<Long> instalmentOrderIds = shown.stream()
            .filter(payment -> payment.getPaymentMethod() == PaymentMethod.INSTALLMENT)
            .map(payment -> payment.getOrder().getId())
            .toList();
        Map<Long, InstallmentApplication> installmentApplications = new HashMap<>();
        if (!instalmentOrderIds.isEmpty()) {
            installments.findByOrderIdIn(instalmentOrderIds).forEach(a -> installmentApplications.put(a.getOrder().getId(), a));
        }
        return shown.stream()
            .map(payment -> toPaymentResponse(payment, installmentApplications.get(payment.getOrder().getId())))
            .toList();
    }

    // READ_COMMITTED: the payment's order is read as a bare id first; with the default snapshot, what is read after waiting for the order lock could be older than the lock
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ManagerPaymentResponse confirmPayLaterPayment(Long paymentId, ManagerPaymentConfirmationRequest request) {
        // the order row first, then the payment (every cancellation and every gateway result takes them in this order), so a cancellation or the expiry job
        // running at the same moment is seen here instead of being written over
        Long orderId = paymentRepository.findOrderIdById(paymentId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khoản thanh toán."));
        Order lockedOrder = orderRepository.findLockedById(orderId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đơn hàng."));
        Payment payment = paymentRepository.findById(paymentId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khoản thanh toán."));
        if (lockedOrder.getStatus() == OrderStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Đơn hàng đã bị hủy nên không xác nhận thu tiền được. Hãy tải lại danh sách.");
        }

        // V24: the down payment of an instalment order can also be taken at the store, once the application is approved
        boolean installment = payment.getPaymentMethod() == PaymentMethod.INSTALLMENT;
        if (payment.getPaymentMethod() != PaymentMethod.PAY_LATER && !installment) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ xác nhận thủ công được khoản trả sau hoặc khoản trả trước của đơn trả góp.");
        }
        if (installment) {
            InstallmentApplication application = installments.findByOrderId(lockedOrder.getId()).orElse(null);
            if (application == null || !InstallmentApplication.APPROVED.equals(application.getStatus())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hồ sơ trả góp chưa được duyệt nên chưa thu được khoản trả trước.");
            }
            // past the deadline the order is about to be cancelled by the expiry job: taking the money now would leave it to be refunded
            if (InstallmentRules.downPaymentOverdue(application.getReviewedAt(), downPaymentHold, LocalDateTime.now())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Đã quá hạn thanh toán khoản trả trước nên đơn hàng sắp bị hủy tự động. Không thu thêm.");
            }
        }
        if (payment.getPaymentStatus() == PaymentStatus.PAID) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoản thanh toán này đã được ghi nhận là đã thu.");
        }
        if (payment.getPaymentStatus() == PaymentStatus.REFUNDED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoản thanh toán đã hoàn tiền nên không xác nhận lại được.");
        }
        // while a card payment page may still be open the customer could pay there too, and the store would have taken the money a second time
        if (installment && payment.getPaymentStatus() == PaymentStatus.PENDING
            && VnPayUtil.attemptMayBeOpen(payment.getTransactionReference(), LocalDateTime.now(VnPayUtil.ZONE))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Khách vừa mở trang thanh toán VNPay cho khoản này. Hãy đợi tối đa 15 phút để biết kết quả rồi mới thu tại cửa hàng.");
        }
        // a down payment whose card payment failed can still be taken at the store; the failed attempt is forgotten
        boolean retryAtStore = installment && payment.getPaymentStatus() == PaymentStatus.FAILED;
        if (payment.getPaymentStatus() != PaymentStatus.PENDING && !retryAtStore) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, installment
                ? "Chỉ thu được khoản trả trước đang chờ thanh toán hoặc có lần thanh toán thẻ bị lỗi."
                : "Chỉ xác nhận được khoản trả sau đang chờ thu.");
        }
        if (retryAtStore) {
            payment.setProviderTxnId(null);
            payment.setProviderResponse(null);
            payment.setVnpayResponseCode(null);
            payment.setVnpayBankCode(null);
            payment.setVnpayCardType(null);
            payment.setVnpaySecureHash(null);
        }

        payment.setPaymentStatus(PaymentStatus.PAID);
        payment.setPaidAt(LocalDateTime.now());
        if (request != null && request.providerTxnId() != null && !request.providerTxnId().isBlank()) {
            payment.setProviderTxnId(request.providerTxnId().trim());
        }
        if (request != null && request.note() != null && !request.note().isBlank()) {
            payment.setProviderResponse(request.note().trim());
        }

        Order order = lockedOrder;
        if (order.getStatus() == OrderStatus.PENDING) {
            order.setStatus(OrderStatus.CONFIRMED);
        }

        ManagerPaymentResponse confirmed = toPaymentResponse(paymentRepository.save(payment));
        auditLog.record("xác nhận đã thu tiền", order.getOrderNumber());
        if (order.getStatus() == OrderStatus.DELIVERED) {
            // V27: the bike was handed over before the money was taken, so the receipt emailed then said "unpaid": send it again, now marked paid
            com.ebike.listener.notification.NotificationEventBridge.publish(new com.ebike.event.notification.OrderDeliveredEvent(order.getId()));
        }
        return confirmed;
    }

    @Override
    @Transactional
    public ManagerPaymentResponse refundPayment(Long paymentId, ManagerPaymentConfirmationRequest request) {
        Payment payment = paymentRepository.findById(paymentId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy thanh toán."));

        if (payment.getPaymentStatus() != PaymentStatus.PAID) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ hoàn tiền được cho khoản đã thanh toán.");
        }
        if (payment.getOrder().getStatus() != OrderStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ hoàn tiền được cho khoản thanh toán của đơn đã hủy.");
        }
        if (request == null || request.note() == null || request.note().isBlank()) {
            // M-22: a refund is money going back to a customer: the manager says how it was returned
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng nhập ghi chú hoàn tiền.");
        }

        payment.setPaymentStatus(PaymentStatus.REFUNDED);
        // the gateway record (a late payment keeps its VNPay JSON) stays; the refund note is added under it
        String gatewayRecord = payment.getProviderResponse();
        payment.setProviderResponse((gatewayRecord == null || gatewayRecord.isBlank() ? "" : gatewayRecord + "\n") + "REFUND NOTE: " + request.note().trim());

        ManagerPaymentResponse refunded = toPaymentResponse(paymentRepository.save(payment));
        auditLog.record("ghi nhận hoàn tiền", payment.getOrder().getOrderNumber());
        return refunded;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ManagerCustomerResponse> getCustomers(String search) {
        List<Order> orders = orderRepository.findAll();

        return userRepository.findAll().stream()
            .filter(this::isCustomer)
            .filter(user -> !"DELETED".equals(user.getAccountStatus()))
            .filter(user -> matchesCustomerSearch(user, search))
            .sorted(Comparator.comparing(User::getCreatedAt).reversed())
            .map(user -> toCustomerResponse(user, orders))
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ManagerRevenueReportResponse getRevenueReport(String rawPeriod, String rawFromDate, String rawToDate) {
        return getRevenueReportForExport(rawPeriod, rawFromDate, rawToDate).report();
    }

    @Override
    @Transactional(readOnly = true)
    public com.ebike.service.report.RevenueReportExportData getRevenueReportForExport(String rawPeriod, String rawFromDate, String rawToDate) {
        String period = normalizePeriod(rawPeriod);
        LocalDate today = LocalDate.now();
        LocalDate fromDate;
        LocalDate toDate;

        if ("custom".equals(period)) {
            fromDate = parseDate(rawFromDate, "Ngày bắt đầu");
            toDate = parseDate(rawToDate, "Ngày kết thúc");
        } else {
            toDate = rawToDate == null || rawToDate.isBlank() ? today : parseDate(rawToDate, "Ngày kết thúc");
            fromDate = rawFromDate == null || rawFromDate.isBlank() ? defaultFromDate(period, toDate) : parseDate(rawFromDate, "Ngày bắt đầu");
        }

        if (fromDate.isAfter(toDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày bắt đầu phải trước hoặc trùng ngày kết thúc.");
        }

        String bucketPeriod = "custom".equals(period) ? resolveCustomBucketPeriod(fromDate, toDate) : period;
        List<Order> orders = orderRepository.findAll();
        List<Order> inScope = orders.stream()
            .filter(this::isCountedOrder)
            .filter(order -> isOnOrAfter(order.getCreatedAt().toLocalDate(), fromDate))
            .filter(order -> !order.getCreatedAt().toLocalDate().isAfter(toDate))
            .toList();

        long totalOrders = inScope.size();
        long successfulOrders = inScope.stream()
            .filter(order -> order.getStatus() == OrderStatus.DELIVERED)
            .count();
        // Revenue is money received in the period (by payment date, like the dashboard), whenever the order was placed.
        List<Order> paidInPeriod = orders.stream()
            .filter(this::countsAsRevenue)
            .filter(order -> {
                LocalDate paid = paymentDate(order);
                return !paid.isBefore(fromDate) && !paid.isAfter(toDate);
            })
            .toList();
        BigDecimal totalRevenue = paidInPeriod.stream()
            .map(this::revenueOf)
            .reduce(ZERO, BigDecimal::add);

        List<ManagerRevenuePeriodPointResponse> breakdown = buildRevenueBreakdown(orders, bucketPeriod, fromDate, toDate);
        List<Order> paidOrders = paidInPeriod;
        List<ManagerTopProductResponse> topProducts = buildTopProducts(paidOrders);
        List<ManagerTopProductResponse> slowProducts = buildSlowProducts(paidOrders);

        ManagerRevenueReportResponse report = new ManagerRevenueReportResponse(
            bucketPeriod.toUpperCase(Locale.ROOT),
            fromDate.toString(),
            toDate.toString(),
            totalOrders,
            successfulOrders,
            totalRevenue,
            breakdown,
            topProducts,
            slowProducts
        );
        // V28: the cancellation rate is cancelled orders over all orders placed in the period (the report above leaves cancelled ones out)
        long placedOrders = orders.stream()
            .filter(order -> isOnOrAfter(order.getCreatedAt().toLocalDate(), fromDate))
            .filter(order -> !order.getCreatedAt().toLocalDate().isAfter(toDate))
            .count();
        return new com.ebike.service.report.RevenueReportExportData(report, placedOrders, placedOrders - totalOrders);
    }

    // The customer may ask to collect the bike on another day; staff then move the hold deadline to match.
    @Override
    @Transactional
    public OrderResponse updatePickupDeadline(Long orderId, com.ebike.dto.manager.request.ManagerPickupDeadlineRequest request) {
        if (request == null || request.pickupDeadlineAt() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng nhập hạn giữ xe.");
        }
        Order order = orderRepository.findById(orderId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đơn hàng."));
        if (order.getStatus() != OrderStatus.READY_FOR_PICKUP) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ đơn đang chờ lấy xe mới có hạn giữ xe.");
        }
        if (!request.pickupDeadlineAt().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hạn giữ xe phải ở tương lai.");
        }
        if (request.pickupDeadlineAt().equals(order.getPickupDeadlineAt())) {
            return toOrderResponse(order);
        }
        order.setPickupDeadlineAt(request.pickupDeadlineAt());
        Order saved = orderRepository.save(order);
        auditLog.record("đổi hạn giữ xe", order.getOrderNumber() + " đến " + request.pickupDeadlineAt());
        if (saved.getUser() != null) {
            Payment payment = saved.getPayment();
            com.ebike.listener.notification.NotificationEventBridge.publish(new com.ebike.event.notification.PickupDeadlineChangedEvent(
                saved.getUser().getId(),
                saved.getId(),
                payment == null ? null : payment.getId(),
                saved.getOrderNumber(),
                saved.getPickupDeadlineAt()
            ));
        }
        return toOrderResponse(saved);
    }

    @Override
    @Transactional
    public OrderResponse updateOrderShipment(Long orderId, ManagerShipmentUpdateRequest request) {
        if (request == null || request.shipmentStatus() == null || request.shipmentStatus().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng chọn trạng thái giao nhận.");
        }

        // locked like the status update, so two requests cannot both move the order to DELIVERED (and send two hand-over emails)
        Order order = orderRepository.findLockedById(orderId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đơn hàng."));

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không cập nhật giao nhận cho đơn đã hủy.");
        }
        if (order.getStatus() == OrderStatus.DELIVERED) {
            // M-18 / U-12: once the bike is handed over the shipment is final
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Đơn đã giao nên không đổi được thông tin giao nhận.");
        }

        Shipment shipment = order.getShipment();
        if (shipment == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Đơn hàng chưa có thông tin giao nhận.");
        }

        ShipmentStatus nextStatus;
        try {
            nextStatus = ShipmentStatus.valueOf(request.shipmentStatus().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trạng thái giao nhận không hợp lệ.");
        }

        // M-18 / U-12: the shipment only moves forward (PENDING, PREPARING, SHIPPED, IN_TRANSIT, DELIVERED); RETURNED is the one way out, and it cancels the order
        ShipmentStatus currentStatus = shipment.getShipmentStatus();
        if (nextStatus != ShipmentStatus.RETURNED && currentStatus != null && nextStatus.ordinal() < currentStatus.ordinal()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trạng thái giao nhận chỉ được chuyển tiến, không lùi lại bước trước.");
        }

        // The shipment must not push the order past a step it has not reached (e.g. a PENDING order straight to DELIVERED).
        // Store-pickup orders never go through a carrier: they wait in READY_FOR_PICKUP and are handed over at the showroom.
        boolean pickup = shipment.getPickupShowroom() != null;
        if (nextStatus == ShipmentStatus.RETURNED) {
            // D3: only a bike that went out with a carrier can come back (a pickup order waits at the store and has its own cancel rules)
            if (pickup) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Đơn nhận tại cửa hàng không có bước vận chuyển nên không hoàn trả được; hãy hủy đơn.");
            }
            boolean withCarrier = order.getStatus() == OrderStatus.SHIPPED
                || currentStatus == ShipmentStatus.SHIPPED || currentStatus == ShipmentStatus.IN_TRANSIT;
            if (!withCarrier) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ hoàn trả được đơn đã giao cho đơn vị vận chuyển.");
            }
            if (request.reason() == null || request.reason().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng nhập lý do hoàn trả.");
            }
        }
        boolean leavingWarehouse = nextStatus == ShipmentStatus.SHIPPED || nextStatus == ShipmentStatus.IN_TRANSIT;
        if (leavingWarehouse && pickup) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Đơn nhận tại cửa hàng không giao đi; hãy chuyển sang \"Chờ lấy\".");
        }
        if (leavingWarehouse && order.getStatus() != OrderStatus.PROCESSING && order.getStatus() != OrderStatus.SHIPPED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ đơn đang xử lý mới giao cho đơn vị vận chuyển được.");
        }
        boolean leavesTheStore = leavingWarehouse || nextStatus == ShipmentStatus.DELIVERED;
        if (leavesTheStore && order.getStatus() != OrderStatus.DELIVERED && order.getStatus() != OrderStatus.SHIPPED && !com.ebike.service.order.OrderUnits.isComplete(order)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Hãy nhập đủ số khung và số máy của từng xe trước khi xe rời cửa hàng (giao đi hoặc bàn giao cho khách).");
        }
        OrderStatus beforeDelivery = pickup ? OrderStatus.READY_FOR_PICKUP : OrderStatus.SHIPPED;
        if (nextStatus == ShipmentStatus.DELIVERED && order.getStatus() != beforeDelivery && order.getStatus() != OrderStatus.DELIVERED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, pickup
                ? "Chỉ đơn đang chờ lấy xe mới chuyển được sang \"Đã nhận\"."
                : "Chỉ đơn đang được giao mới chuyển được sang \"Đã giao\".");
        }

        // M-20: the bike is handed over only once it is paid; a pay-later order collected on delivery is marked paid first
        if (nextStatus == ShipmentStatus.DELIVERED && com.ebike.service.order.impl.OrderServiceImpl.isUnpaid(order)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, com.ebike.service.order.impl.OrderServiceImpl.unpaidMessage(order));
        }

        shipment.setShipmentStatus(nextStatus);
        if (request.trackingNumber() != null) {
            String trackingNumber = request.trackingNumber().trim();
            shipment.setTrackingNumber(trackingNumber.isBlank() ? null : trackingNumber);
        }

        LocalDateTime now = LocalDateTime.now();
        if ((nextStatus == ShipmentStatus.SHIPPED || nextStatus == ShipmentStatus.IN_TRANSIT) && shipment.getShippedAt() == null) {
            shipment.setShippedAt(now);
        }
        if (nextStatus == ShipmentStatus.DELIVERED) {
            if (shipment.getShippedAt() == null) {
                shipment.setShippedAt(now);
            }
            if (shipment.getDeliveredAt() == null) {
                shipment.setDeliveredAt(now);
            }
        }

        if (nextStatus == ShipmentStatus.RETURNED) {
            // D3: the carrier brought the bike back: the order is cancelled and the stock restored by the same code as a staff cancellation
            orderService.cancelReturnedOrder(order, request.reason());
        } else {
            syncOrderStatusWithShipment(order, nextStatus);
        }
        OrderResponse updated = toOrderResponse(orderRepository.save(order));
        auditLog.record("cập nhật giao nhận", order.getOrderNumber() + ": " + nextStatus
            + (nextStatus == ShipmentStatus.RETURNED ? " (đơn đã hủy, hoàn kho): " + request.reason().trim() : ""));
        return updated;
    }

    @Override
    @Transactional
    @Caching(evict = {
        @CacheEvict(cacheNames = CacheNames.PRODUCT_LIST_CACHE, allEntries = true),
        @CacheEvict(cacheNames = CacheNames.PRODUCT_DETAIL_CACHE, allEntries = true)
    })
    public ProductSummaryDto updateProductStock(Long productId, ManagerProductStockUpdateRequest request) {
        if (request == null || request.stockQuantity() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng nhập số lượng tồn kho.");
        }
        if (request.stockQuantity() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Số lượng tồn kho không được âm.");
        }

        Product product = productRepository.findById(productId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sản phẩm."));

        // Orders need stock in the product and in the chosen colour, so a total typed here would not make any
        // colour available. For a product with colours the total is the sum of the colours (see updateVariantStock).
        if (product.getVariants().stream().anyMatch(variant -> Boolean.TRUE.equals(variant.getActive()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Sản phẩm có nhiều màu: hãy sửa tồn kho từng màu, tổng tồn kho sẽ tự tính.");
        }

        String note = adjustmentNote(request);
        // V26: locked and re-read first, so the figure the change is measured from is the one in the database
        stockLedger.lock(List.of(product), List.of());
        Integer stockBefore = product.getStockQuantity();
        product.setStockQuantity(request.stockQuantity());
        int delta = StockRules.adjustmentDelta(stockBefore, request.stockQuantity());
        if (delta != 0) {
            stockLedger.record(List.of(StockLedger.Entry.of(product, null, delta, StockMovementReason.ADJUSTMENT, note)), null, null, null, stockLedger.currentStaff());
        }
        auditLog.record("sửa tồn kho", product.getName() + ": " + request.stockQuantity());
        return productService.toSummaryDto(productRepository.save(product));
    }

    @Override
    @Transactional
    @Caching(evict = {
        @CacheEvict(cacheNames = CacheNames.PRODUCT_LIST_CACHE, allEntries = true),
        @CacheEvict(cacheNames = CacheNames.PRODUCT_DETAIL_CACHE, allEntries = true)
    })
    public ProductSummaryDto updateVariantStock(Long productId, Long variantId, ManagerProductStockUpdateRequest request) {
        if (request == null || request.stockQuantity() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng nhập số lượng tồn kho.");
        }
        if (request.stockQuantity() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Số lượng tồn kho không được âm.");
        }

        Product product = productRepository.findById(productId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sản phẩm."));
        ProductVariant variant = product.getVariants().stream()
            .filter(candidate -> candidate.getId() != null && candidate.getId().equals(variantId))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy màu này của sản phẩm."));

        String note = adjustmentNote(request);
        // V26: the bike and all its colours are locked and re-read first (the bike's total is the sum of its colours), so a sale at the same moment is not overwritten
        stockLedger.lock(List.of(product), List.copyOf(product.getVariants()));
        Integer stockBefore = variant.getStockQuantity();
        variant.setStockQuantity(request.stockQuantity());
        int delta = StockRules.adjustmentDelta(stockBefore, request.stockQuantity());
        if (delta != 0) {
            stockLedger.record(List.of(StockLedger.Entry.of(product, variant, delta, StockMovementReason.ADJUSTMENT, note)), null, null, null, stockLedger.currentStaff());
        }
        // Only active colours can be ordered, so only they make up what the product has in stock.
        product.setStockQuantity(product.getVariants().stream()
            .filter(candidate -> Boolean.TRUE.equals(candidate.getActive()))
            .mapToInt(candidate -> candidate.getStockQuantity() == null ? 0 : candidate.getStockQuantity())
            .sum());
        auditLog.record("sửa tồn kho theo màu", product.getName() + " / " + variant.getColorName() + ": " + request.stockQuantity());
        ProductSummaryDto summary = productService.toSummaryDto(productRepository.save(product));
        // V22: customers waiting for this colour hear about it only when it goes from sold out to in stock.
        if (Boolean.TRUE.equals(variant.getActive()) && StockAlertRules.isRestock(stockBefore, request.stockQuantity())) {
            stockAlerts.notifyRestocked(variant);
        }
        return summary;
    }

    /** V26: the note typed with a stock edit (optional, cleaned) after the figure and the note have been checked. */
    private static String adjustmentNote(ManagerProductStockUpdateRequest request) {
        if (request.stockQuantity() > StockRules.MAX_STOCK) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tồn kho không được vượt quá " + StockRules.MAX_STOCK + " xe.");
        }
        String note = StockRules.clean(request.note());
        if (note != null && note.length() > StockRules.MAX_NOTE_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ghi chú không được vượt quá " + StockRules.MAX_NOTE_LENGTH + " ký tự.");
        }
        return note;
    }

    private boolean isCustomer(User user) {
        // a customer record: holds CUSTOMER and no administrator role (an account that is also an ADMIN or SUPER_ADMIN is not shown to managers)
        return user.getRoles().stream().map(Role::getName).anyMatch(ROLE_CUSTOMER::equals)
            && !com.ebike.security.AdminAccounts.hasAdminRole(user);
    }

    private boolean matchesCustomerSearch(User user, String rawSearch) {
        if (isBlank(rawSearch)) {
            return true;
        }
        String search = rawSearch.trim().toLowerCase(Locale.ROOT);
        return containsIgnoreCase(user.getUsername(), search)
            || containsIgnoreCase(user.getEmail(), search)
            || containsIgnoreCase(user.getFirstName(), search)
            || containsIgnoreCase(user.getLastName(), search);
    }

    private boolean matchesPaymentStatus(Payment payment, String rawStatus) {
        if (isBlank(rawStatus)) {
            return true;
        }
        try {
            return payment.getPaymentStatus() == PaymentStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bộ lọc trạng thái thanh toán không hợp lệ.");
        }
    }

    private boolean matchesPaymentMethod(Payment payment, String rawMethod) {
        if (isBlank(rawMethod)) {
            return true;
        }
        try {
            return payment.getPaymentMethod() == PaymentMethod.valueOf(rawMethod.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bộ lọc phương thức thanh toán không hợp lệ.");
        }
    }

    private boolean matchesPaymentSearch(Payment payment, String rawSearch) {
        if (isBlank(rawSearch)) {
            return true;
        }
        String search = rawSearch.trim().toLowerCase(Locale.ROOT);
        Order order = payment.getOrder();
        Shipment shipment = order.getShipment();

        return containsIgnoreCase(order.getOrderNumber(), search)
            || containsIgnoreCase(order.getCustomerEmail(), search)
            || containsIgnoreCase(payment.getTransactionReference(), search)
            || containsIgnoreCase(payment.getProviderTxnId(), search)
            || containsIgnoreCase(shipment == null ? null : shipment.getRecipientName(), search)
            || containsIgnoreCase(shipment == null ? null : shipment.getPhoneNumber(), search);
    }

    /**
     * THE revenue definition, shared by the dashboard, the revenue report (totals and breakdown) and a customer's total spent: the amount of a payment
     * that is PAID (a REFUNDED one is money given back) on an order that is not CANCELLED (its money is to be refunded, not earned).
     */
    private boolean countsAsRevenue(Order order) {
        return isCountedOrder(order) && hasPaidPayment(order);
    }

    private BigDecimal revenueOf(Order order) {
        return order.getPayment().getAmount();
    }

    /** Revenue received between two dates, by payment date. */
    private BigDecimal sumRevenueWithin(List<Order> orders, LocalDate fromDate, LocalDate toDate) {
        return orders.stream()
            .filter(this::countsAsRevenue)
            .filter(order -> {
                LocalDate paid = paymentDate(order);
                return !paid.isBefore(fromDate) && !paid.isAfter(toDate);
            })
            .map(this::revenueOf)
            .reduce(ZERO, BigDecimal::add);
    }

    private ManagerCustomerResponse toCustomerResponse(User user, List<Order> orders) {
        List<Order> customerOrders = orders.stream()
            .filter(order -> order.getUser() != null)
            .filter(order -> user.getId().equals(order.getUser().getId()))
            .toList();

        BigDecimal totalSpent = customerOrders.stream()
            .filter(this::countsAsRevenue)
            .map(this::revenueOf)
            .reduce(ZERO, BigDecimal::add);

        return new ManagerCustomerResponse(
            user.getId(),
            user.getUsername(),
            user.getEmail(),
            user.getFirstName(),
            user.getLastName(),
            user.getActive(),
            user.getVerified(),
            customerOrders.size(),
            totalSpent,
            user.getCreatedAt()
        );
    }

    private ManagerPaymentResponse toPaymentResponse(Payment payment) {
        InstallmentApplication application = payment.getPaymentMethod() != PaymentMethod.INSTALLMENT ? null
            : installments.findByOrderId(payment.getOrder().getId()).orElse(null);
        return toPaymentResponse(payment, application);
    }

    private ManagerPaymentResponse toPaymentResponse(Payment payment, InstallmentApplication application) {
        Order order = payment.getOrder();
        Shipment shipment = order.getShipment();

        return new ManagerPaymentResponse(
            payment.getId(),
            order.getId(),
            order.getOrderNumber(),
            shipment == null ? null : shipment.getRecipientName(),
            order.getCustomerEmail(),
            payment.getAmount(),
            payment.getCurrency(),
            payment.getPaymentMethod().name(),
            payment.getPaymentStatus().name(),
            payment.getTransactionReference(),
            payment.getProviderTxnId(),
            payment.getProviderResponse(),
            payment.getPaidAt(),
            order.getCreatedAt(),
            order.getStatus().name(),
            application == null ? null : application.getStatus(),
            application != null && InstallmentApplication.APPROVED.equals(application.getStatus())
                && InstallmentRules.downPaymentOverdue(application.getReviewedAt(), downPaymentHold, LocalDateTime.now()),
            payment.getPaymentStatus() == PaymentStatus.PAID && order.getStatus() == OrderStatus.CANCELLED
        );
    }

    private OrderResponse toOrderResponse(Order order) {
        Shipment shipment = order.getShipment();
        Payment payment = order.getPayment();
        return new OrderResponse(
            order.getId(),
            order.getUser() == null ? null : order.getUser().getId(),
            order.getOrderNumber(),
            order.getStatus().name(),
            order.getSubtotal(),
            order.getShippingFee(),
            order.getDiscountAmount(),
            order.getRegistrationFee(),
            Boolean.TRUE.equals(order.getIncludeRegistrationService()),
            order.getTotalAmount(),
            payment == null ? null : payment.getPaymentMethod().name(),
            payment == null ? null : payment.getPaymentStatus().name(),
            order.getNotes(),
            order.getCustomerEmail(),
            order.getCancellationReason(),
            order.getCancellationReviewNote(),
            order.getCancellationRequestedFromStatus() == null ? null : order.getCancellationRequestedFromStatus().name(),
            order.getCancellationRequestedBy() == null ? null : order.getCancellationRequestedBy().getId(),
            order.getCancellationRequestedAt(),
            order.getCancellationReviewedAt(),
            order.getCreatedAt(),
            order.getUpdatedAt(),
            order.getPickupDeadlineAt(),
            order.getItems().stream()
                .sorted(Comparator.comparing(OrderItem::getId))
                .map(item -> new com.ebike.dto.order.response.OrderItemResponse(
                    item.getId(),
                    item.getProduct().getId(),
                    item.getProductName(),
                    item.getUnitPrice(),
                    item.getQuantity(),
                    item.getLineTotal(),
                    item.getProductVariant() == null ? null : item.getProductVariant().getId(),
                    item.getProductVariant() == null ? null : item.getProductVariant().getColorName(),
                    com.ebike.service.order.OrderUnits.requiresNumbers(item),
                    item.getUnits().stream().map(unit -> new com.ebike.dto.order.response.OrderItemUnitResponse(unit.getId(), unit.getFrameNumber(), unit.getEngineNumber())).toList()
                ))
                .toList(),
            shipment == null ? null : new com.ebike.dto.order.response.ShipmentResponse(
                shipment.getId(),
                shipment.getShipmentStatus().name(),
                shipment.getRecipientName(),
                shipment.getPhoneNumber(),
                shipment.getRecipientEmail(),
                shipment.getPickupDistrict(),
                shipment.getDetailedAddress(),
                shipment.getShippingAddress(),
                shipment.getTrackingNumber(),
                shipment.getShippedAt(),
                shipment.getDeliveredAt(),
                shipment.getPickupShowroom() == null ? null : new com.ebike.dto.order.response.ShowroomResponse(
                    shipment.getPickupShowroom().getId(),
                    shipment.getPickupShowroom().getName(),
                    shipment.getPickupShowroom().getCity(),
                    shipment.getPickupShowroom().getDistrict(),
                    shipment.getPickupShowroom().getAddress(),
                    shipment.getPickupShowroom().getPhone(),
                    shipment.getPickupShowroom().getOpeningHours(),
                    shipment.getPickupShowroom().getActive()
                )
            )
        );
    }

    private boolean containsIgnoreCase(String value, String search) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(search);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private void syncOrderStatusWithShipment(Order order, ShipmentStatus shipmentStatus) {
        switch (shipmentStatus) {
            case PREPARING -> {
                if (order.getStatus() == OrderStatus.PENDING || order.getStatus() == OrderStatus.CONFIRMED) {
                    order.setStatus(OrderStatus.PROCESSING);
                }
            }
            case SHIPPED, IN_TRANSIT -> order.setStatus(OrderStatus.SHIPPED);
            case DELIVERED -> order.setStatus(OrderStatus.DELIVERED);
            default -> {
            }
        }
    }

    private String normalizeOptional(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private String normalizePeriod(String rawPeriod) {
        String period = rawPeriod == null ? "day" : rawPeriod.trim().toLowerCase(Locale.ROOT);
        if (!List.of("day", "month", "quarter", "year", "custom").contains(period)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kỳ báo cáo phải là ngày, tháng, quý, năm hoặc tùy chọn.");
        }
        return period;
    }

    private LocalDate parseDate(String rawValue, String fieldName) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, fieldName + " là bắt buộc");
        }
        try {
            return LocalDate.parse(rawValue.trim());
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, fieldName + " không hợp lệ, định dạng đúng là yyyy-MM-dd");
        }
    }

    private LocalDate defaultFromDate(String period, LocalDate toDate) {
        return switch (period) {
            case "month" -> toDate.minusMonths(11).withDayOfMonth(1);
            case "quarter" -> toDate.minusMonths(21).withDayOfMonth(1);
            case "year" -> toDate.minusYears(4).withDayOfYear(1);
            default -> toDate.minusDays(29);
        };
    }

    private String resolveCustomBucketPeriod(LocalDate fromDate, LocalDate toDate) {
        long days = toDate.toEpochDay() - fromDate.toEpochDay() + 1;
        if (days <= 62) {
            return "day";
        }
        if (days <= 730) {
            return "month";
        }
        return "year";
    }

    private boolean isCountedOrder(Order order) {
        return order.getStatus() != OrderStatus.CANCELLED;
    }

    /** The day the money arrived; older rows without a payment time fall back to the order date. */
    private LocalDate paymentDate(Order order) {
        LocalDateTime paidAt = order.getPayment().getPaidAt();
        return (paidAt != null ? paidAt : order.getCreatedAt()).toLocalDate();
    }

    private boolean hasPaidPayment(Order order) {
        Payment payment = order.getPayment();
        return payment != null && payment.getPaymentStatus() == PaymentStatus.PAID;
    }

    private boolean isOnOrAfter(LocalDate value, LocalDate fromDate) {
        return !value.isBefore(fromDate);
    }

    private List<ManagerRevenuePeriodPointResponse> buildRevenueBreakdown(
        List<Order> orders,
        String period,
        LocalDate fromDate,
        LocalDate toDate
    ) {
        List<BucketRange> buckets = buildBucketRanges(period, fromDate, toDate);
        return buckets.stream()
            .map(bucket -> {
                long orderCount = orders.stream()
                    .filter(this::isCountedOrder)
                    .filter(order -> {
                        LocalDate createdAt = order.getCreatedAt().toLocalDate();
                        return !createdAt.isBefore(bucket.start()) && !createdAt.isAfter(bucket.end());
                    })
                    .count();

                BigDecimal revenue = sumRevenueWithin(orders, bucket.start(), bucket.end());

                return new ManagerRevenuePeriodPointResponse(bucket.label(), orderCount, revenue);
            })
            .toList();
    }

    private List<BucketRange> buildBucketRanges(String period, LocalDate fromDate, LocalDate toDate) {
        List<BucketRange> buckets = new ArrayList<>();

        switch (period) {
            case "month" -> {
                YearMonth cursor = YearMonth.from(fromDate);
                YearMonth end = YearMonth.from(toDate);
                while (!cursor.isAfter(end)) {
                    LocalDate start = cursor.atDay(1);
                    LocalDate endOfMonth = cursor.atEndOfMonth();
                    if (start.isBefore(fromDate)) {
                        start = fromDate;
                    }
                    if (endOfMonth.isAfter(toDate)) {
                        endOfMonth = toDate;
                    }
                    buckets.add(new BucketRange(cursor.toString(), start, endOfMonth));
                    cursor = cursor.plusMonths(1);
                }
            }
            case "quarter" -> {
                LocalDate cursor = quarterStart(fromDate);
                while (!cursor.isAfter(toDate)) {
                    LocalDate quarterEnd = quarterEnd(cursor);
                    LocalDate bucketStart = cursor.isBefore(fromDate) ? fromDate : cursor;
                    LocalDate bucketEnd = quarterEnd.isAfter(toDate) ? toDate : quarterEnd;
                    buckets.add(new BucketRange(quarterLabel(cursor), bucketStart, bucketEnd));
                    cursor = quarterStart(quarterEnd.plusDays(1));
                }
            }
            case "year" -> {
                int year = fromDate.getYear();
                int endYear = toDate.getYear();
                while (year <= endYear) {
                    LocalDate start = LocalDate.of(year, 1, 1);
                    LocalDate end = LocalDate.of(year, 12, 31);
                    if (start.isBefore(fromDate)) {
                        start = fromDate;
                    }
                    if (end.isAfter(toDate)) {
                        end = toDate;
                    }
                    buckets.add(new BucketRange(String.valueOf(year), start, end));
                    year += 1;
                }
            }
            default -> {
                LocalDate cursor = fromDate;
                while (!cursor.isAfter(toDate)) {
                    buckets.add(new BucketRange(cursor.toString(), cursor, cursor));
                    cursor = cursor.plusDays(1);
                }
            }
        }

        return buckets;
    }

    private LocalDate quarterStart(LocalDate date) {
        int quarter = (date.getMonthValue() - 1) / 3;
        return LocalDate.of(date.getYear(), quarter * 3 + 1, 1);
    }

    private LocalDate quarterEnd(LocalDate quarterStartDate) {
        return quarterStartDate.plusMonths(3).minusDays(1);
    }

    private String quarterLabel(LocalDate quarterStartDate) {
        int quarter = (quarterStartDate.getMonthValue() - 1) / 3 + 1;
        return quarterStartDate.getYear() + "-Q" + quarter;
    }

    private List<ManagerTopProductResponse> buildTopProducts(List<Order> paidOrders) {
        Map<Long, TopProductAccumulator> aggregates = new HashMap<>();

        for (Order order : paidOrders) {
            for (OrderItem item : order.getItems()) {
                Long productId = item.getProduct().getId();
                TopProductAccumulator accumulator = aggregates.computeIfAbsent(
                    productId,
                    ignored -> new TopProductAccumulator(productId, item.getProductName())
                );
                accumulator.quantitySold += item.getQuantity();
                accumulator.revenue = accumulator.revenue.add(
                    item.getLineTotal() == null ? ZERO : item.getLineTotal()
                );
            }
        }

        return aggregates.values().stream()
            .sorted(Comparator.comparing((TopProductAccumulator accumulator) -> accumulator.revenue).reversed())
            .limit(10)
            .map(accumulator -> new ManagerTopProductResponse(
                accumulator.productId,
                accumulator.productName,
                accumulator.quantitySold,
                accumulator.revenue
            ))
            .toList();
    }

    private List<ManagerTopProductResponse> buildSlowProducts(List<Order> paidOrders) {
        Map<Long, TopProductAccumulator> aggregates = new HashMap<>();

        for (Product product : productRepository.findAll()) {
            if (Boolean.FALSE.equals(product.getActive())) {
                continue;
            }
            aggregates.put(product.getId(), new TopProductAccumulator(product.getId(), product.getName()));
        }

        for (Order order : paidOrders) {
            for (OrderItem item : order.getItems()) {
                Long productId = item.getProduct().getId();
                TopProductAccumulator accumulator = aggregates.computeIfAbsent(
                    productId,
                    ignored -> new TopProductAccumulator(productId, item.getProductName())
                );
                accumulator.quantitySold += item.getQuantity();
                accumulator.revenue = accumulator.revenue.add(
                    item.getLineTotal() == null ? ZERO : item.getLineTotal()
                );
            }
        }

        return aggregates.values().stream()
            .sorted(
                Comparator
                    .comparing((TopProductAccumulator accumulator) -> accumulator.quantitySold)
                    .thenComparing(accumulator -> accumulator.revenue)
                    .thenComparing(accumulator -> accumulator.productName, String.CASE_INSENSITIVE_ORDER)
            )
            .limit(10)
            .map(accumulator -> new ManagerTopProductResponse(
                accumulator.productId,
                accumulator.productName,
                accumulator.quantitySold,
                accumulator.revenue
            ))
            .toList();
    }

    private record BucketRange(String label, LocalDate start, LocalDate end) {
    }

    private static final class TopProductAccumulator {
        private final Long productId;
        private final String productName;
        private long quantitySold;
        private BigDecimal revenue = ZERO;

        private TopProductAccumulator(Long productId, String productName) {
            this.productId = productId;
            this.productName = productName;
        }
    }
}
