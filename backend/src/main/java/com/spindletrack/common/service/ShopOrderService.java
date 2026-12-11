package com.spindletrack.common.service;

import com.spindletrack.common.model.UserAccount;
import com.spindletrack.common.util.ShopOperationPolicy;
import com.spindletrack.common.repository.UserAccountRepository;
import com.spindletrack.common.util.OrderPricing;
import com.spindletrack.common.util.Money;
import com.spindletrack.common.util.FirestoreSupport;
import com.spindletrack.security.FirebaseAdminTokenVerifier;
import com.spindletrack.security.FirebasePrincipal;
import com.spindletrack.owner.service.OwnerShopService;
import com.spindletrack.payment.paypal.PayPalGateway;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QuerySnapshot;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.spindletrack.common.model.LaundryStage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ShopOrderService {
    private static final Logger log = LoggerFactory.getLogger(ShopOrderService.class);
    private static final String SHOPS = "shops";
    private static final String SERVICES = "services";
    private static final String ORDERS = "orders";
    private static final String COUNTERS = "orderCounters";
    private static final String HISTORY = "orderStageHistory";
    private static final String PRICE_LOG = "priceLog";
    private static final String AUDIT_LOG = "auditLog";
    private static final String PAYMENTS = "payments";
    private static final String CHECKOUT_DRAFTS = "checkoutDrafts";
    private static final String CHECKOUT_DRAFT_LOCKS = "checkoutDraftLocks";
    private static final Duration CHECKOUT_DRAFT_TTL = Duration.ofMinutes(15);
    private static final int PAGE_SIZE = 20;
    private static final int HISTORY_ROW_LIMIT = 50;
    private static final BigDecimal MAX_KILOS = new BigDecimal("999.99");
    private static final BigDecimal MAX_PRICE = new BigDecimal("999999.99");
    public static final Duration PAYMENT_LOCK_LEASE = Duration.ofSeconds(60);
    public static final Duration PAYMENT_SYNC_MIN_INTERVAL = Duration.ofSeconds(3);
    private final FirebaseAdminTokenVerifier firebase;
    private final PayPalGateway payPal;
    private final UserAccountRepository userAccounts;
    private final com.spindletrack.common.repository.OrderStatusStore orderStatusStore;

    public ShopOrderService(FirebaseAdminTokenVerifier firebase) { this(firebase, null, null, null); }
    public ShopOrderService(FirebaseAdminTokenVerifier firebase, PayPalGateway payPal) { this(firebase, payPal, null, null); }
    public ShopOrderService(FirebaseAdminTokenVerifier firebase, PayPalGateway payPal, UserAccountRepository userAccounts) {
        this(firebase, payPal, userAccounts, null);
    }
    @Autowired
    public ShopOrderService(FirebaseAdminTokenVerifier firebase, PayPalGateway payPal, UserAccountRepository userAccounts,
            com.spindletrack.common.repository.OrderStatusStore orderStatusStore) {
        this.firebase = firebase;
        this.payPal = payPal;
        this.userAccounts = userAccounts;
        this.orderStatusStore = orderStatusStore;
    }

    public record AddOnSelection(@NotBlank(message = "Choose an add-on.") String addOnId,
            @NotNull(message = "Add-on quantity is required.") @Min(value = 1, message = "Add-on quantity must be at least 1.") @Max(value = 999, message = "Add-on quantity must be no more than 999.") Integer quantity) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CreateOrderRequest(@NotBlank(message = "Customer name is required.") @Size(max = 120, message = "Customer name must be 120 characters or fewer.") String customerName,
            @NotBlank(message = "Customer mobile number is required.") @Size(max = 32, message = "Customer mobile number is too long.") String mobile,
            @NotBlank(message = "Choose a service.") String serviceId,
            @JsonAlias("kilos") @NotNull(message = "Quantity is required.") @DecimalMin(value = "0.0", inclusive = false, message = "Quantity must be greater than zero.") @Digits(integer = 3, fraction = 2, message = "Quantity must be no more than 999.99 with at most 2 decimal places.") BigDecimal quantity,
            @DecimalMin(value = "0.0", inclusive = false, message = "Actual weight must be greater than zero.") @Digits(integer = 3, fraction = 2, message = "Actual weight must be no more than 999.99 with at most 2 decimal places.") BigDecimal actualWeightKg,
            @Size(max = 20, message = "An order can contain at most 20 add-on rows.") List<@Valid AddOnSelection> addOns,
            @Size(max = 1000, message = "Notes must be 1000 characters or fewer.") String notes,
            @Email(message = "Enter a valid customer email address.") @Size(max = 254, message = "Customer email is too long.") String customerEmail,
            @NotBlank(message = "Choose CASH or ONLINE as the payment method.") String paymentMethodPreference,
            @NotBlank(message = "Choose PAY_NOW or PAY_AT_CLAIM as the payment timing.") String paymentTiming,
            @NotBlank(message = "A client request UUID is required.") String clientRequestId) {
        public CreateOrderRequest(String customerName, String mobile, String serviceId, BigDecimal quantity, BigDecimal ignoredTotal,
                String notes, String customerEmail) {
            this(customerName, mobile, serviceId, quantity, null, List.of(), notes, customerEmail, "CASH", "PAY_AT_CLAIM", UUID.randomUUID().toString());
        }
        public CreateOrderRequest(String customerName, String mobile, String serviceId, BigDecimal quantity, BigDecimal ignoredTotal, String notes) {
            this(customerName, mobile, serviceId, quantity, null, List.of(), notes, null, "CASH", "PAY_AT_CLAIM", UUID.randomUUID().toString());
        }
        public CreateOrderRequest(String customerName, String mobile, String serviceId, BigDecimal quantity, BigDecimal ignoredTotal,
                String notes, String customerEmail, String paymentMethodPreference, String paymentTiming, String clientRequestId) {
            this(customerName, mobile, serviceId, quantity, null, List.of(), notes, customerEmail,
                    paymentMethodPreference, paymentTiming, clientRequestId);
        }
    }
    public record PriceChangeRequest(@NotNull(message = "Total price is required.") @DecimalMin(value = "0.0", message = "Total price cannot be negative.") @Digits(integer = 6, fraction = 2, message = "Total price must be no more than 999999.99 with at most 2 decimal places.") BigDecimal totalPrice) {}

    public record CheckoutDraftLine(String id, String name, String unit, BigDecimal unitPrice, int quantity,
            BigDecimal lineTotal) {}

    public record CheckoutDraft(String id, String shopId, String shopName, String status, boolean expired,
            String customerName, String customerEmail, String serviceId, String serviceName, String billingType,
            BigDecimal quantity, String unit, BigDecimal serviceSubtotal, BigDecimal addOnsSubtotal,
            List<CheckoutDraftLine> addOns, BigDecimal totalPrice, String currency, String notes,
            Instant expiresAt, Instant createdAt, String createdByName, String paypalOrderId, String approvalUrl,
            Instant paidAt, String orderId, String orderCode) {
        @JsonProperty("quantityUnit") public String quantityUnit() { return unit; }
    }

    public record CheckoutDraftPayPalResult(CheckoutDraft draft, String paypalOrderId, String approvalUrl) {
        @JsonProperty("paymentLinkId") public String paymentLinkId() { return paypalOrderId; }
        @JsonProperty("paymentLinkUrl") public String paymentLinkUrl() { return approvalUrl; }
    }

    public record CheckoutDraftSyncResult(String draftId, String status, String paypalStatus) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UpdateOrderRequest(@NotBlank(message = "Customer name is required.") @Size(max = 120, message = "Customer name must be 120 characters or fewer.") String customerName,
            @NotBlank(message = "Customer mobile number is required.") @Size(max = 32, message = "Customer mobile number is too long.") String mobile,
            @NotBlank(message = "Choose a service.") String serviceId,
            @JsonAlias("kilos") @NotNull(message = "Quantity is required.") @DecimalMin(value = "0.0", inclusive = false, message = "Quantity must be greater than zero.") @Digits(integer = 3, fraction = 2, message = "Quantity must be no more than 999.99 with at most 2 decimal places.") BigDecimal quantity,
            @DecimalMin(value = "0.0", inclusive = false, message = "Actual weight must be greater than zero.") @Digits(integer = 3, fraction = 2, message = "Actual weight must be no more than 999.99 with at most 2 decimal places.") BigDecimal actualWeightKg,
            @Size(max = 20, message = "An order can contain at most 20 add-on rows.") List<@Valid AddOnSelection> addOns,
            @Size(max = 1000, message = "Notes must be 1000 characters or fewer.") String notes) {}
    public record DeleteOrderRequest(@Size(max = 300, message = "The deletion reason must be 300 characters or fewer.") String reason) {}
    public record OrderAuditChange(String field, String previousValue, String newValue) {}
    public record OrderAuditEntry(String id, String action, String changedByUid, String changedByName,
            Instant changedAt, String reason, List<OrderAuditChange> changes) {}
    public record ExpectedStageRequest(@NotBlank(message = "The current stage is required.") String expectedStage,
            @NotBlank(message = "A client request UUID is required.") String clientRequestId) {}
    public record PaymentLinkRequest(@NotBlank(message = "A client request UUID is required.") String clientRequestId) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PayPalOrderRequest(String clientRequestId) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PayPalCaptureRequest(String paypalOrderId) {}
    public record PaymentSyncResult(String orderId, String paymentStatus, String paypalStatus) {}
    public record OrderSummary(String id, String shopId, String orderCode, String customerName, String mobile,
            String customerUserId, String serviceId, String serviceName, BigDecimal kilos, BigDecimal totalPrice,
            String notes, LaundryStage stage, Instant createdAt, String createdBy, String paymentStatus,
            String paymentMethod, Instant paidAt, String paidByUid, String paidByName, String paymentLinkId,
            String paymentLinkUrl, Long paymentAmountCentavos, String paymentOrderIdReference, String unit,
            String paymentMethodPreference, String paymentTiming, String billingType, BigDecimal actualWeightKg) {
        @JsonProperty("quantity") public BigDecimal quantity() { return kilos; }
        @JsonProperty("quantityUnit") public String quantityUnit() { return unit; }
        public OrderSummary(String id, String shopId, String orderCode, String customerName, String mobile,
                String customerUserId, String serviceId, String serviceName, BigDecimal kilos, BigDecimal totalPrice,
                String notes, LaundryStage stage, Instant createdAt, String createdBy, String paymentStatus,
                String paymentMethod, Instant paidAt, String paidByUid, String paidByName, String paymentLinkId,
                String paymentLinkUrl, Long paymentAmountCentavos, String paymentOrderIdReference, String unit,
                String paymentMethodPreference, String paymentTiming) {
            this(id, shopId, orderCode, customerName, mobile, customerUserId, serviceId, serviceName, kilos, totalPrice,
                    notes, stage, createdAt, createdBy, paymentStatus, paymentMethod, paidAt, paidByUid, paidByName,
                    paymentLinkId, paymentLinkUrl, paymentAmountCentavos, paymentOrderIdReference, unit,
                    paymentMethodPreference, paymentTiming, OrderPricing.billingType(null, unit), null);
        }
        public OrderSummary(String id, String shopId, String orderCode, String customerName, String mobile,
                String customerUserId, String serviceId, String serviceName, BigDecimal kilos, BigDecimal totalPrice,
                String notes, LaundryStage stage, Instant createdAt, String createdBy, String paymentStatus,
                String paymentMethod, Instant paidAt, String paidByUid, String paidByName, String paymentLinkId,
                String paymentLinkUrl, Long paymentAmountCentavos, String paymentOrderIdReference, String unit) {
            this(id, shopId, orderCode, customerName, mobile, customerUserId, serviceId, serviceName, kilos, totalPrice,
                    notes, stage, createdAt, createdBy, paymentStatus, paymentMethod, paidAt, paidByUid, paidByName,
                    paymentLinkId, paymentLinkUrl, paymentAmountCentavos, paymentOrderIdReference, unit, "CASH", "PAY_NOW");
        }
        public OrderSummary(String id, String shopId, String orderCode, String customerName, String mobile,
                String customerUserId, String serviceId, String serviceName, BigDecimal kilos, BigDecimal totalPrice,
                String notes, LaundryStage stage, Instant createdAt, String createdBy, String paymentStatus,
                String paymentMethod, Instant paidAt, String paidByUid, String paidByName, String paymentLinkId,
                String paymentLinkUrl, Long paymentAmountCentavos, String paymentOrderIdReference) {
            this(id, shopId, orderCode, customerName, mobile, customerUserId, serviceId, serviceName, kilos, totalPrice,
                    notes, stage, createdAt, createdBy, paymentStatus, paymentMethod, paidAt, paidByUid, paidByName,
                    paymentLinkId, paymentLinkUrl, paymentAmountCentavos, paymentOrderIdReference, "kg", "CASH", "PAY_NOW");
        }
        public OrderSummary(String id, String shopId, String orderCode, String customerName, String mobile,
                String customerUserId, String serviceId, String serviceName, BigDecimal kilos, BigDecimal totalPrice,
                String notes, LaundryStage stage, Instant createdAt, String createdBy, String paymentStatus,
                String paymentMethod, Instant paidAt, String paidByUid, String paidByName) {
            this(id, shopId, orderCode, customerName, mobile, customerUserId, serviceId, serviceName, kilos, totalPrice,
                    notes, stage, createdAt, createdBy, paymentStatus, paymentMethod, paidAt, paidByUid, paidByName,
                    null, null, null, null, "kg", "CASH", "PAY_NOW");
        }
    }
    public record PayPalOrderResult(OrderSummary order, String paypalOrderId, String approvalUrl) {
        @JsonProperty("paymentLinkId") public String paymentLinkId() { return paypalOrderId; }
        @JsonProperty("paymentLinkUrl") public String paymentLinkUrl() { return approvalUrl; }
    }
    public record StageHistory(String id, LaundryStage stage, String changedBy, String changedByName, Instant changedAt) {}
    public record PriceHistory(String id, BigDecimal previousPrice, BigDecimal newPrice, String changedByUid,
            String changedByName, Instant changedAt) {}
    public record ServiceSnapshot(String id, String name, String category, String billingType,
            BigDecimal unitPrice, BigDecimal capacityKg, BigDecimal minimumKg, String notes) {}
    public record OrderAddOnLine(String id, String name, String unit, BigDecimal unitPrice,
            int quantity, BigDecimal lineTotal) {}
    public record Invoice(String shopName, String shopContactNumber, String orderCode, Instant createdAt,
            String customerName, ServiceSnapshot service, BigDecimal quantity, String quantityUnit,
            BigDecimal actualWeightKg, BigDecimal billedWeightKg, List<OrderAddOnLine> addOns, BigDecimal serviceSubtotal,
            BigDecimal addOnsSubtotal, BigDecimal total, String paymentMethod, String paymentTiming,
            String paymentStatus, Instant paidAt) {}
    public record OrderDetail(OrderSummary order, List<StageHistory> history, List<PriceHistory> priceLog,
            List<OrderAuditEntry> audit, Invoice invoice) {
        public OrderDetail(OrderSummary order, List<StageHistory> history, List<PriceHistory> priceLog, Invoice invoice) {
            this(order, history, priceLog, List.of(), invoice);
        }
        public OrderDetail(OrderSummary order, List<StageHistory> history, List<PriceHistory> priceLog) {
            this(order, history, priceLog, List.of(), null);
        }
    }
    public record OrdersPage(List<OrderSummary> content, int number, int size, long totalElements, int totalPages) {}
    public record CustomerMatch(String name) {}
    public record CustomerOrderSummary(String id, String orderCode, String shopName, String serviceName,
            BigDecimal kilos, BigDecimal totalPrice, LaundryStage stage, String paymentStatus,
            String paymentMethod, Instant paidAt, Instant createdAt, String unit,
            String billingType, BigDecimal actualWeightKg, String paymentMethodPreference,
            String paymentTiming, String paypalOrderId, String paymentLinkUrl, String shopImageUrl) {
        @JsonProperty("quantity") public BigDecimal quantity() { return kilos; }
        @JsonProperty("quantityUnit") public String quantityUnit() { return unit; }
        public CustomerOrderSummary(String id, String orderCode, String shopName, String serviceName,
                BigDecimal kilos, BigDecimal totalPrice, LaundryStage stage, String paymentStatus,
                String paymentMethod, Instant paidAt, Instant createdAt, String unit,
                String billingType, BigDecimal actualWeightKg) {
            this(id, orderCode, shopName, serviceName, kilos, totalPrice, stage, paymentStatus,
                    paymentMethod, paidAt, createdAt, unit, billingType, actualWeightKg,
                    null, "PAY_NOW", null, null, null);
        }
        public CustomerOrderSummary(String id, String orderCode, String shopName, String serviceName,
                BigDecimal kilos, BigDecimal totalPrice, LaundryStage stage, String paymentStatus,
                String paymentMethod, Instant paidAt, Instant createdAt, String unit) {
            this(id, orderCode, shopName, serviceName, kilos, totalPrice, stage, paymentStatus,
                    paymentMethod, paidAt, createdAt, unit, OrderPricing.billingType(null, unit), null);
        }
    }
    public record CustomerStageEvent(LaundryStage stage, Instant changedAt) {}
    public record CustomerPaymentEvent(String status, String method, Instant occurredAt) {}
    public record CustomerOrdersPage(List<CustomerOrderSummary> content, int number, int size, long totalElements, int totalPages) {}
    public record CustomerOrderDetail(CustomerOrderSummary order, List<CustomerStageEvent> history,
            List<CustomerPaymentEvent> paymentHistory, Invoice invoice) {
        public CustomerOrderDetail(CustomerOrderSummary order, List<CustomerStageEvent> history,
                List<CustomerPaymentEvent> paymentHistory) {
            this(order, history, paymentHistory, null);
        }
    }

    public CustomerMatch findCustomerForOrder(FirebasePrincipal principal, String email) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        String normalized = UserAccountRepository.normalizeEmail(email);
        if (normalized.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the customer's exact email address.");
        Firestore db = firebase.firestore();
        requireActiveShop(FirestoreSupport.await(db.collection(SHOPS).document(shopId).get()));
        if (userAccounts == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Customer account lookup is unavailable.");
        UserAccount customer = userAccounts.findVerifiedCustomerByEmail(normalized).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "No verified customer account matches that email."));
        return new CustomerMatch(customer.fullName());
    }

    public CustomerOrdersPage listMyOrders(FirebasePrincipal principal, int page) {
        requireRole(principal, "CUSTOMER");
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be zero or greater.");
        String userId = requireUserId(principal);
        Firestore db = firebase.firestore();
        QuerySnapshot rows = FirestoreSupport.await(db.collection(ORDERS).whereEqualTo("customerUserId", userId).get());
        List<CustomerOrderSummary> matches = new ArrayList<>();
        for (DocumentSnapshot row : rows.getDocuments()) {
            if (!isDeleted(row)) matches.add(customerSummary(db, row));
        }
        matches.sort(Comparator.comparing(CustomerOrderSummary::createdAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(CustomerOrderSummary::id));
        int from = (int) Math.min((long) page * PAGE_SIZE, matches.size());
        int to = Math.min(from + PAGE_SIZE, matches.size());
        int totalPages = matches.isEmpty() ? 0 : (matches.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        return new CustomerOrdersPage(List.copyOf(matches.subList(from, to)), page, PAGE_SIZE, matches.size(), totalPages);
    }

    public CustomerOrderDetail getMyOrder(FirebasePrincipal principal, String orderId) {
        requireRole(principal, "CUSTOMER");
        String userId = requireUserId(principal);
        String id = requireId(orderId);
        Firestore db = firebase.firestore();
        DocumentSnapshot order = FirestoreSupport.await(db.collection(ORDERS).document(id).get());
        if (!order.exists() || isDeleted(order) || !userId.equals(order.getString("customerUserId")))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order was not found.");
        String shopId = order.getString("shopId");
        DocumentSnapshot shop = shopId == null || shopId.isBlank() ? null
                : FirestoreSupport.await(db.collection(SHOPS).document(shopId).get());
        QuerySnapshot historyRows = FirestoreSupport.await(db.collection(HISTORY)
                .whereEqualTo("shopId", shopId).whereEqualTo("orderId", id)
                .orderBy("changedAt", Query.Direction.DESCENDING).limit(HISTORY_ROW_LIMIT).get());
        List<CustomerStageEvent> history = new ArrayList<>();
        for (DocumentSnapshot row : historyRows.getDocuments())
            history.add(new CustomerStageEvent(parseStage(row.getString("stage")), instant(row.get("changedAt"))));
        history.sort(Comparator.comparing(CustomerStageEvent::changedAt, Comparator.nullsLast(Comparator.naturalOrder())));
        QuerySnapshot paymentRows = FirestoreSupport.await(db.collection(PAYMENTS)
                .whereEqualTo("shopId", shopId).whereEqualTo("orderId", id).get());
        List<CustomerPaymentEvent> payments = new ArrayList<>();
        for (DocumentSnapshot row : paymentRows.getDocuments()) {
            String status = row.getString("status");
            String method = resolvedPaymentEventMethod(row);
            if (status != null && method != null) payments.add(new CustomerPaymentEvent(status, method,
                    instant("PAID".equals(status) ? row.get("updatedAt") : row.get("createdAt"))));
        }
        payments.sort(Comparator.comparing(CustomerPaymentEvent::occurredAt, Comparator.nullsLast(Comparator.naturalOrder())));
        boolean isPaidOrder = "PAID".equals(order.getString("paymentStatus"));
        Invoice customerInvoice = isPaidOrder ? invoice(order, shop) : null;
        CustomerOrderSummary summary = customerSummary(db, order);
        ensureOrderStatus(id, shopId, order.getString("customerUserId"), order.getString("stage"),
                order.getString("paymentStatus"));
        return new CustomerOrderDetail(summary, List.copyOf(history), List.copyOf(payments), customerInvoice);
    }

    public OrdersPage list(FirebasePrincipal principal, String stageValue, String search, int page) {
        requireRole(principal, "OWNER", "STAFF");
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be zero or greater.");
        LaundryStage stage = parseStage(stageValue);
        String shopId = requireShop(principal.shopId());
        Firestore db = firebase.firestore();
        requireActiveShop(FirestoreSupport.await(db.collection(SHOPS).document(shopId).get()));
        QuerySnapshot query = FirestoreSupport.await(db.collection(ORDERS).whereEqualTo("shopId", shopId).get());
        String needle = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<OrderSummary> matches = new ArrayList<>();
        for (DocumentSnapshot snapshot : query.getDocuments()) {
            if (isDeleted(snapshot)) continue;
            OrderSummary order = mapOrder(snapshot);
            if (stage != null && order.stage() != stage) continue;
            if (!needle.isEmpty() && !order.orderCode().toLowerCase(Locale.ROOT).contains(needle)
                    && !order.customerName().toLowerCase(Locale.ROOT).contains(needle)) continue;
            matches.add(order);
        }
        matches.sort(Comparator.comparing(OrderSummary::createdAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(OrderSummary::id));
        int from = (int) Math.min((long) page * PAGE_SIZE, matches.size());
        int to = Math.min(from + PAGE_SIZE, matches.size());
        int totalPages = matches.isEmpty() ? 0 : (matches.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        return new OrdersPage(List.copyOf(matches.subList(from, to)), page, PAGE_SIZE, matches.size(), totalPages);
    }

    public OrderDetail get(FirebasePrincipal principal, String orderId) {
        requireRole(principal, "OWNER", "STAFF");
        String shopId = requireShop(principal.shopId());
        String id = requireId(orderId);
        Firestore db = firebase.firestore();
        requireActiveShop(FirestoreSupport.await(db.collection(SHOPS).document(shopId).get()));
        DocumentReference orderRef = db.collection(ORDERS).document(id);
        DocumentSnapshot snapshot = FirestoreSupport.await(orderRef.get());
        requireVisible(snapshot, shopId);
        QuerySnapshot historyRows = FirestoreSupport.await(db.collection(HISTORY)
                .whereEqualTo("shopId", shopId).whereEqualTo("orderId", id)
                .orderBy("changedAt", Query.Direction.DESCENDING).limit(HISTORY_ROW_LIMIT).get());
        List<StageHistory> history = new ArrayList<>();
        for (DocumentSnapshot row : historyRows.getDocuments()) history.add(mapHistory(row));
        history.sort(Comparator.comparing(StageHistory::changedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(StageHistory::id));
        QuerySnapshot priceRows = FirestoreSupport.await(orderRef.collection(PRICE_LOG).get());
        List<PriceHistory> prices = new ArrayList<>();
        for (DocumentSnapshot row : priceRows.getDocuments()) prices.add(mapPriceHistory(row));
        prices.sort(Comparator.comparing(PriceHistory::changedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(PriceHistory::id));
        QuerySnapshot auditRows = FirestoreSupport.await(orderRef.collection(AUDIT_LOG).get());
        List<OrderAuditEntry> audits = new ArrayList<>();
        for (DocumentSnapshot row : auditRows.getDocuments()) audits.add(mapAudit(row));
        audits.sort(Comparator.comparing(OrderAuditEntry::changedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(OrderAuditEntry::id, Comparator.reverseOrder()));
        DocumentSnapshot shopSnapshot = FirestoreSupport.await(db.collection(SHOPS).document(shopId).get());
        requireActiveShop(shopSnapshot);
        OrderSummary order = mapOrder(snapshot);
        ensureOrderStatus(order);
        return new OrderDetail(order, List.copyOf(history), List.copyOf(prices), List.copyOf(audits),
                invoice(snapshot, shopSnapshot));
    }

    public OrderSummary create(FirebasePrincipal principal, CreateOrderRequest request) {
        return create(principal, request, null);
    }

    private OrderSummary create(FirebasePrincipal principal, CreateOrderRequest request, BigDecimal expectedTotal) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        if (request == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Order details are required.");
        String requestedCustomerName = request.customerName() == null ? "" : request.customerName().trim();
        String normalizedCustomerEmail = UserAccountRepository.normalizeEmail(request.customerEmail());
        UserAccount linkedCustomer = null;
        if (!normalizedCustomerEmail.isBlank()) {
            if (userAccounts == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Customer account lookup is unavailable.");
            linkedCustomer = userAccounts.findVerifiedCustomerByEmail(normalizedCustomerEmail).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "No verified customer account matches that email."));
        }
        final UserAccount resolvedCustomer = linkedCustomer;
        String mobile = normalizeMobile(request.mobile());
        String serviceId = requireId(request.serviceId());
        BigDecimal quantity = validateKilos(request.quantity());
        BigDecimal actualWeightKg = validateActualWeight(request.actualWeightKg());
        List<AddOnSelection> requestedAddOns = request.addOns() == null ? List.of() : new ArrayList<>(request.addOns());
        validateAddOnSelections(requestedAddOns);
        final List<AddOnSelection> addOnSelections = List.copyOf(requestedAddOns);
        String paymentMethodPreference = validatePaymentMethodPreference(request.paymentMethodPreference());
        String paymentTiming = validatePaymentTiming(request.paymentTiming());
        String clientRequestId = validateClientRequestId(request.clientRequestId());
        String notes = request.notes() == null ? "" : request.notes().trim();
        String addOnFingerprint = addOnSelections.stream().map(line -> line.addOnId() + ":" + line.quantity()).reduce((a, b) -> a + "," + b).orElse("");
        String requestFingerprint = orderRequestFingerprint(requestedCustomerName, mobile, serviceId, quantity.toPlainString(),
                actualWeightKg == null ? "" : actualWeightKg.toPlainString(), addOnFingerprint, notes, normalizedCustomerEmail,
                paymentMethodPreference, paymentTiming);

        if (mobile.length() < 7 || mobile.length() > 15) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid mobile number with 7 to 15 digits.");

        Firestore db = firebase.firestore();
        DocumentReference shop = db.collection(SHOPS).document(shopId);
        DocumentReference counter = db.collection(COUNTERS).document(shopId);
        DocumentReference service = db.collection(SERVICES).document(serviceId);
        DocumentReference customer = resolvedCustomer == null ? null : db.collection("users").document(resolvedCustomer.id());
        var requestCollection = shop.collection("orderCreateRequests");
        DocumentReference requestKey = requestCollection == null ? null : requestCollection.document(clientRequestId);
        DocumentReference order = db.collection(ORDERS).document();
        DocumentReference stageHistory = db.collection(HISTORY).document();
        DocumentReference priceHistory = order.collection(PRICE_LOG).document();
        String changedBy = userId(principal);
        String changedByUid = principal.uid();
        String changedByName = displayName(principal);
        Instant createdAt = Instant.now();

        OrderSummary created = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop));
            requireActiveShop(shopSnapshot);
            DocumentSnapshot requestSnapshot = requestKey == null ? null : FirestoreSupport.await(tx.get(requestKey));
            if (requestSnapshot != null && requestSnapshot.exists()) {
                if (!requestFingerprint.equals(requestSnapshot.getString("requestFingerprint")))
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "This client request UUID was already used for different order details.");
                String existingOrderId = requestSnapshot.getString("orderId");
                if (existingOrderId == null || existingOrderId.isBlank())
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "The prior order request needs reconciliation.");
                DocumentSnapshot existingOrder = FirestoreSupport.await(tx.get(db.collection(ORDERS).document(existingOrderId)));
                requireOwned(existingOrder, shopId);
                return mapOrder(existingOrder);
            }
            DocumentSnapshot counterSnapshot = FirestoreSupport.await(tx.get(counter));
            DocumentSnapshot serviceSnapshot = FirestoreSupport.await(tx.get(service));
            DocumentSnapshot customerSnapshot = customer == null ? null : FirestoreSupport.await(tx.get(customer));
            requireActiveService(serviceSnapshot, shopId);
            if ((serviceSnapshot.getString("billingType") == null || serviceSnapshot.getString("billingType").isBlank())
                    && (serviceSnapshot.getString("unit") == null || serviceSnapshot.getString("unit").isBlank()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has no billing unit. Update the service before creating an order.");
            if (customerSnapshot != null && (!customerSnapshot.exists()
                    || !Boolean.TRUE.equals(customerSnapshot.getBoolean("active"))
                    || !Boolean.TRUE.equals(customerSnapshot.getBoolean("emailVerified"))
                    || !"CUSTOMER".equals(customerSnapshot.getString("role"))
                    || !normalizedCustomerEmail.equals(customerSnapshot.getString("normalizedEmail")))) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No verified customer account matches that email.");
            }
            String customerName = customerSnapshot == null ? requestedCustomerName
                    : firstNonBlank(customerSnapshot.getString("displayName"), customerSnapshot.getString("fullName"));
            if (customerName.isBlank()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No verified customer account matches that email.");
            String billingType = OrderPricing.billingType(serviceSnapshot.getString("billingType"), serviceSnapshot.getString("unit"));
            if (!List.of("PER_KG", "PER_LOAD", "PER_PIECE", "FLAT").contains(billingType))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has an unsupported billing type.");
            OrderPricing.validateQuantity(billingType, quantity);
            if (actualWeightKg != null && !"PER_LOAD".equals(billingType))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Actual weight is only available for per-load services.");
            BigDecimal serviceUnitPrice = requireCatalogPrice(serviceSnapshot.get("pricePerUnit"), "Service");
            BigDecimal capacityKg = OrderPricing.decimal(serviceSnapshot.get("capacityKg"));
            BigDecimal minimumKg = OrderPricing.decimal(serviceSnapshot.get("minimumKg"));
            if (capacityKg != null && (capacityKg.compareTo(BigDecimal.ZERO) <= 0 || capacityKg.compareTo(MAX_KILOS) > 0 || capacityKg.scale() > 2))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has an invalid load capacity.");
            if (minimumKg != null && (minimumKg.compareTo(BigDecimal.ZERO) <= 0 || minimumKg.compareTo(MAX_KILOS) > 0 || minimumKg.scale() > 2))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has an invalid minimum weight.");
            if (!"PER_KG".equals(billingType)) minimumKg = null;
            if (actualWeightKg != null && capacityKg != null
                    && actualWeightKg.compareTo(capacityKg.multiply(quantity)) > 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Actual weight exceeds the selected service's combined load capacity.");
            String unit = OrderPricing.unit(billingType);
            BigDecimal serviceSubtotal = OrderPricing.serviceSubtotal(billingType, serviceUnitPrice, quantity, minimumKg);
            List<DocumentSnapshot> addOnSnapshots = new ArrayList<>();
            Map<String, Long> stockDeductions = new HashMap<>();
            Map<String, DocumentReference> stockReferences = new HashMap<>();
            List<OrderAddOnLine> addOnLines = new ArrayList<>();
            List<Map<String, Object>> addOnValues = new ArrayList<>();
            BigDecimal addOnsSubtotal = BigDecimal.ZERO.setScale(2);
            for (AddOnSelection selected : addOnSelections) {
                DocumentReference addOnRef = db.collection("addOns").document(selected.addOnId());
                DocumentSnapshot addOnSnapshot = FirestoreSupport.await(tx.get(addOnRef));
                requireActiveAddOn(addOnSnapshot, shopId);
                ShopAddOnCatalog.AddOn addOn = ShopAddOnCatalog.map(addOnSnapshot);
                BigDecimal addOnPrice = OrderPricing.money(addOn.addOnPrice());
                BigDecimal lineTotal = OrderPricing.lineTotal(addOnPrice, BigDecimal.valueOf(selected.quantity()));
                addOnSnapshots.add(addOnSnapshot);
                addOnLines.add(new OrderAddOnLine(addOn.id(), addOn.itemName(), addOn.unit(), addOnPrice,
                        selected.quantity(), lineTotal));
                Map<String, Object> line = new HashMap<>();
                line.put("id", addOn.id()); line.put("name", addOn.itemName()); line.put("unit", addOn.unit());
                line.put("unitPrice", addOnPrice.doubleValue()); line.put("quantity", selected.quantity());
                line.put("lineTotal", lineTotal.doubleValue());
                addOnValues.add(line);
                addOnsSubtotal = addOnsSubtotal.add(lineTotal).setScale(2, RoundingMode.HALF_UP);
                if (addOn.trackStock()) {
                    if (addOn.stockOnHand() == null || addOn.stockOnHand() < 0)
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock tracking is enabled but stock is unavailable for " + addOn.itemName() + ".");
                    long deduction = (long) addOn.stockDeductionPerUnit() * selected.quantity();
                    stockDeductions.merge(addOn.id(), deduction, Long::sum);
                    stockReferences.put(addOn.id(), addOnRef);
                }
            }
            Map<String, Integer> remainingStock = new HashMap<>();
            for (int i = 0; i < addOnSelections.size(); i++) {
                AddOnSelection selected = addOnSelections.get(i);
                ShopAddOnCatalog.AddOn addOn = ShopAddOnCatalog.map(addOnSnapshots.get(i));
                if (!addOn.trackStock() || remainingStock.containsKey(addOn.id())) continue;
                long deduction = stockDeductions.getOrDefault(addOn.id(), 0L);
                if (deduction > addOn.stockOnHand())
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient stock for " + addOn.itemName() + ". Available: " + addOn.stockOnHand() + ".");
                remainingStock.put(addOn.id(), Math.toIntExact(addOn.stockOnHand() - deduction));
            }
            BigDecimal total = serviceSubtotal.add(addOnsSubtotal).setScale(2, RoundingMode.HALF_UP);
            if (total.compareTo(MAX_PRICE) > 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Computed order total exceeds PHP 999999.99.");
            if (expectedTotal != null && total.compareTo(expectedTotal) != 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The service prices changed before this order could be created. Ask the customer to retry the checkout.");
            long nextNumber = (counterSnapshot.exists() && counterSnapshot.getLong("lastNumber") != null
                    ? counterSnapshot.getLong("lastNumber") : 0L) + 1L;
            String code = "O-" + String.format(Locale.ROOT, "%06d", nextNumber);
            String serviceName = serviceSnapshot.getString("name");
            Map<String, Object> orderValues = new HashMap<>();
            orderValues.put("shopId", shopId);
            orderValues.put("orderCode", code);
            orderValues.put("customerName", customerName);
            orderValues.put("mobile", mobile);
            orderValues.put("customerUserId", resolvedCustomer == null ? null : resolvedCustomer.id());
            orderValues.put("serviceId", serviceId);
            orderValues.put("serviceName", serviceName);
            Map<String, Object> serviceValues = new HashMap<>();
            serviceValues.put("id", serviceId); serviceValues.put("name", serviceName);
            serviceValues.put("category", first(serviceSnapshot.getString("category"), "Other"));
            serviceValues.put("billingType", billingType); serviceValues.put("unitPrice", serviceUnitPrice.doubleValue());
            serviceValues.put("capacityKg", capacityKg == null ? null : capacityKg.doubleValue());
            serviceValues.put("minimumKg", minimumKg == null ? null : minimumKg.doubleValue());
            serviceValues.put("notes", first(serviceSnapshot.getString("notes"), ""));
            orderValues.put("service", serviceValues);
            orderValues.put("quantity", quantity.doubleValue());
            orderValues.put("quantityUnit", unit);
            orderValues.put("unit", unit);
            if ("PER_KG".equals(billingType)) orderValues.put("kilos", quantity.doubleValue());
            if (actualWeightKg != null) orderValues.put("actualWeightKg", actualWeightKg.doubleValue());
            if ("PER_KG".equals(billingType) && minimumKg != null && minimumKg.compareTo(quantity) > 0)
                orderValues.put("billedWeightKg", minimumKg.doubleValue());
            orderValues.put("addOns", List.copyOf(addOnValues));
            orderValues.put("serviceSubtotal", serviceSubtotal.doubleValue());
            orderValues.put("addOnsSubtotal", addOnsSubtotal.doubleValue());
            orderValues.put("total", total.doubleValue());
            orderValues.put("paymentMethodPreference", paymentMethodPreference);
            orderValues.put("paymentTiming", paymentTiming);
            orderValues.put("totalPriceCentavos", Money.toCentavos(total));
            orderValues.put("notes", notes);
            orderValues.put("stage", LaundryStage.RECEIVED.name());
            orderValues.put("paymentStatus", "UNPAID");
            orderValues.put("paymentMethod", null);
            orderValues.put("paidAt", null);
            orderValues.put("paidByUid", null);
            orderValues.put("paidByName", null);
            orderValues.put("createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            orderValues.put("createdBy", changedBy);
            Map<String, Object> priceValues = priceHistoryValues(null, total, changedByUid, changedByName);
            for (Map.Entry<String, Integer> stock : remainingStock.entrySet())
                tx.update(stockReferences.get(stock.getKey()), Map.of("stockOnHand", stock.getValue(),
                        "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            tx.set(counter, Map.of("shopId", shopId, "lastNumber", nextNumber));
            tx.create(order, orderValues);
            if (requestKey != null) tx.create(requestKey, Map.of("shopId", shopId, "requestFingerprint", requestFingerprint, "orderId", order.getId(), "createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            tx.create(stageHistory, historyValues(shopId, order.getId(), LaundryStage.RECEIVED, changedBy, changedByName));
            tx.create(priceHistory, priceValues);
            return new OrderSummary(order.getId(), shopId, code, customerName, mobile, resolvedCustomer == null ? null : resolvedCustomer.id(), serviceId, serviceName,
                    quantity, total, notes, LaundryStage.RECEIVED, createdAt, changedBy, "UNPAID", null, null, null, null,
                    null, null, null, null, unit, paymentMethodPreference, paymentTiming, billingType, actualWeightKg);
        });
        mirrorOrderStatus(created);
        return created;
    }

    public CheckoutDraft createCheckoutDraft(FirebasePrincipal principal, CreateOrderRequest request) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        if (request == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Checkout details are required.");
        String paymentMethodPreference = validatePaymentMethodPreference(request.paymentMethodPreference());
        String paymentTiming = validatePaymentTiming(request.paymentTiming());
        if (!"ONLINE".equals(paymentMethodPreference) || !"PAY_NOW".equals(paymentTiming))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Checkout drafts are only available for online payment with pay now.");
        String customerEmail = UserAccountRepository.normalizeEmail(request.customerEmail());
        if (customerEmail.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Link a verified customer account before confirming an online pay-now order.");
        if (userAccounts == null)
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Customer account lookup is unavailable.");
        UserAccount linkedCustomer = userAccounts.findVerifiedCustomerByEmail(customerEmail).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "No verified customer account matches that email."));

        String requestedCustomerName = request.customerName() == null ? "" : request.customerName().trim();
        String mobile = normalizeMobile(request.mobile());
        if (mobile.length() < 7 || mobile.length() > 15)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid mobile number with 7 to 15 digits.");
        String serviceId = requireId(request.serviceId());
        BigDecimal quantity = validateKilos(request.quantity());
        BigDecimal actualWeightKg = validateActualWeight(request.actualWeightKg());
        List<AddOnSelection> requestedAddOns = request.addOns() == null ? List.of() : new ArrayList<>(request.addOns());
        validateAddOnSelections(requestedAddOns);
        List<AddOnSelection> addOnSelections = List.copyOf(requestedAddOns);
        String notes = request.notes() == null ? "" : request.notes().trim();
        String clientRequestId = validateClientRequestId(request.clientRequestId());
        String addOnFingerprint = addOnSelections.stream()
                .map(line -> line.addOnId() + ":" + line.quantity()).reduce((a, b) -> a + "," + b).orElse("");
        String requestFingerprint = orderRequestFingerprint(requestedCustomerName, mobile, serviceId,
                quantity.toPlainString(), actualWeightKg == null ? "" : actualWeightKg.toPlainString(), addOnFingerprint,
                notes, customerEmail, paymentMethodPreference, paymentTiming);

        Firestore db = firebase.firestore();
        DocumentReference shop = db.collection(SHOPS).document(shopId);
        DocumentReference service = db.collection(SERVICES).document(serviceId);
        DocumentReference customer = db.collection("users").document(linkedCustomer.id());
        DocumentReference requestKey = shop.collection("checkoutDraftRequests").document(clientRequestId);
        DocumentReference draft = db.collection(CHECKOUT_DRAFTS).document();
        DocumentReference lock = db.collection(CHECKOUT_DRAFT_LOCKS).document(linkedCustomer.id());
        String draftId = draft.getId();
        Instant createdAt = Instant.now();
        Instant expiresAt = createdAt.plus(CHECKOUT_DRAFT_TTL);
        String actorUid = principal.uid();
        String actorUserId = userId(principal);
        String actorName = displayName(principal);
        final String customerEmailValue = customerEmail;
        final String mobileValue = mobile;

        CheckoutDraft created = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop));
            requireActiveShop(shopSnapshot);
            DocumentSnapshot requestSnapshot = FirestoreSupport.await(tx.get(requestKey));
            if (requestSnapshot.exists()) {
                if (!requestFingerprint.equals(requestSnapshot.getString("requestFingerprint")))
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "This client request UUID was already used for different checkout details.");
                String existingId = requestSnapshot.getString("draftId");
                if (existingId == null || existingId.isBlank())
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "The prior checkout request needs reconciliation.");
                DocumentSnapshot existing = FirestoreSupport.await(tx.get(db.collection(CHECKOUT_DRAFTS).document(existingId)));
                if (!existing.exists() || !shopId.equals(existing.getString("shopId")))
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "The prior checkout draft is unavailable.");
                return mapCheckoutDraft(existing);
            }

            DocumentSnapshot customerSnapshot = FirestoreSupport.await(tx.get(customer));
            if (!customerSnapshot.exists()
                    || !Boolean.TRUE.equals(customerSnapshot.getBoolean("active"))
                    || !Boolean.TRUE.equals(customerSnapshot.getBoolean("emailVerified"))
                    || !"CUSTOMER".equals(customerSnapshot.getString("role"))
                    || !customerEmailValue.equals(customerSnapshot.getString("normalizedEmail"))) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No verified customer account matches that email.");
            }
            String customerUid = linkedCustomer.firebaseUid();
            if (customerUid == null || customerUid.isBlank())
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The linked customer account has no sign-in identity.");
            String customerName = firstNonBlank(customerSnapshot.getString("displayName"),
                    customerSnapshot.getString("fullName"));
            if (customerName.isBlank()) customerName = requestedCustomerName;
            if (customerName.isBlank())
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No verified customer account matches that email.");

            DocumentSnapshot lockSnapshot = FirestoreSupport.await(tx.get(lock));
            if (lockSnapshot.exists()) {
                String lockedDraftId = lockSnapshot.getString("draftId");
                if (lockedDraftId != null && !lockedDraftId.isBlank()) {
                    DocumentSnapshot lockedDraft = FirestoreSupport.await(tx.get(
                            db.collection(CHECKOUT_DRAFTS).document(lockedDraftId)));
                    if (lockedDraft.exists() && shopId.equals(lockedDraft.getString("shopId"))) {
                        String lockedStatus = effectiveCheckoutDraftStatus(lockedDraft);
                        if (isActiveCheckoutDraftStatus(lockedStatus)) {
                            if (requestFingerprint.equals(lockedDraft.getString("requestFingerprint")))
                                return mapCheckoutDraft(lockedDraft);
                            throw new ResponseStatusException(HttpStatus.CONFLICT,
                                    "This customer already has a checkout waiting for payment. Cancel it before confirming another.");
                        }
                    }
                }
            }

            DocumentSnapshot serviceSnapshot = FirestoreSupport.await(tx.get(service));
            requireActiveService(serviceSnapshot, shopId);
            String configuredBillingType = serviceSnapshot.getString("billingType");
            String configuredUnit = serviceSnapshot.getString("unit");
            if ((configuredBillingType == null || configuredBillingType.isBlank())
                    && (configuredUnit == null || configuredUnit.isBlank()))
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The selected service has no billing unit. Update the service before creating an order.");
            String billingType = OrderPricing.billingType(configuredBillingType, configuredUnit);
            if (!List.of("PER_KG", "PER_LOAD", "PER_PIECE", "FLAT").contains(billingType))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has an unsupported billing type.");
            OrderPricing.validateQuantity(billingType, quantity);
            if (actualWeightKg != null && !"PER_LOAD".equals(billingType))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Actual weight is only available for per-load services.");
            BigDecimal serviceUnitPrice = requireCatalogPrice(serviceSnapshot.get("pricePerUnit"), "Service");
            BigDecimal capacityKg = OrderPricing.decimal(serviceSnapshot.get("capacityKg"));
            BigDecimal minimumKg = OrderPricing.decimal(serviceSnapshot.get("minimumKg"));
            if (capacityKg != null && (capacityKg.compareTo(BigDecimal.ZERO) <= 0
                    || capacityKg.compareTo(MAX_KILOS) > 0 || capacityKg.scale() > 2))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has an invalid load capacity.");
            if (minimumKg != null && (minimumKg.compareTo(BigDecimal.ZERO) <= 0
                    || minimumKg.compareTo(MAX_KILOS) > 0 || minimumKg.scale() > 2))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has an invalid minimum weight.");
            if (!"PER_KG".equals(billingType)) minimumKg = null;
            if (actualWeightKg != null && capacityKg != null && actualWeightKg.compareTo(capacityKg.multiply(quantity)) > 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Actual weight exceeds the selected service's combined load capacity.");
            String unit = OrderPricing.unit(billingType);
            BigDecimal serviceSubtotal = OrderPricing.serviceSubtotal(billingType, serviceUnitPrice, quantity, minimumKg);
            List<CheckoutDraftLine> addOnLines = new ArrayList<>();
            List<Map<String, Object>> addOnValues = new ArrayList<>();
            BigDecimal addOnsSubtotal = BigDecimal.ZERO.setScale(2);
            for (AddOnSelection selected : addOnSelections) {
                DocumentReference addOnRef = db.collection("addOns").document(selected.addOnId());
                DocumentSnapshot addOnSnapshot = FirestoreSupport.await(tx.get(addOnRef));
                requireActiveAddOn(addOnSnapshot, shopId);
                ShopAddOnCatalog.AddOn addOn = ShopAddOnCatalog.map(addOnSnapshot);
                BigDecimal addOnPrice = OrderPricing.money(addOn.addOnPrice());
                BigDecimal lineTotal = OrderPricing.lineTotal(addOnPrice, BigDecimal.valueOf(selected.quantity()));
                addOnLines.add(new CheckoutDraftLine(addOn.id(), addOn.itemName(), addOn.unit(), addOnPrice,
                        selected.quantity(), lineTotal));
                Map<String, Object> line = new HashMap<>();
                line.put("id", addOn.id()); line.put("name", addOn.itemName()); line.put("unit", addOn.unit());
                line.put("unitPrice", addOnPrice.doubleValue()); line.put("quantity", selected.quantity());
                line.put("lineTotal", lineTotal.doubleValue());
                addOnValues.add(line);
                addOnsSubtotal = addOnsSubtotal.add(lineTotal).setScale(2, RoundingMode.HALF_UP);
            }
            BigDecimal total = serviceSubtotal.add(addOnsSubtotal).setScale(2, RoundingMode.HALF_UP);
            if (total.compareTo(MAX_PRICE) > 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Computed checkout total exceeds PHP 999999.99.");
            if (Money.toCentavos(total) < 100)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Online payments require a total of at least ₱1.00.");

            Map<String, Object> values = new HashMap<>();
            values.put("shopId", shopId);
            values.put("shopName", first(shopSnapshot.getString("name"), "Laundry shop"));
            values.put("shopContactNumber", first(shopSnapshot.getString("contactNumber"), ""));
            values.put("customerUserId", linkedCustomer.id());
            values.put("customerUid", customerUid);
            values.put("customerName", customerName);
            values.put("customerEmail", customerEmailValue);
            values.put("mobile", mobileValue);
            values.put("serviceId", serviceId);
            values.put("serviceName", serviceSnapshot.getString("name"));
            values.put("billingType", billingType);
            values.put("quantity", quantity.doubleValue());
            values.put("quantityUnit", unit);
            values.put("unit", unit);
            if (actualWeightKg != null) values.put("actualWeightKg", actualWeightKg.doubleValue());
            values.put("serviceSubtotal", serviceSubtotal.doubleValue());
            values.put("addOnsSubtotal", addOnsSubtotal.doubleValue());
            values.put("addOns", List.copyOf(addOnValues));
            values.put("totalPrice", total.doubleValue());
            values.put("totalPriceCentavos", Money.toCentavos(total));
            values.put("currency", "PHP");
            values.put("notes", notes);
            values.put("paymentMethodPreference", "ONLINE");
            values.put("paymentTiming", "PAY_NOW");
            values.put("status", "AWAITING_PAYMENT");
            values.put("requestFingerprint", requestFingerprint);
            values.put("clientRequestId", clientRequestId);
            values.put("createdByUid", actorUid);
            values.put("createdByUserId", actorUserId);
            values.put("createdByName", actorName);
            values.put("createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            values.put("expiresAt", java.util.Date.from(expiresAt));
            values.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.create(draft, values);
            tx.create(requestKey, Map.of("shopId", shopId, "requestFingerprint", requestFingerprint,
                    "draftId", draftId, "createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            tx.set(lock, Map.of("shopId", shopId, "customerUserId", linkedCustomer.id(), "draftId", draftId,
                    "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            return new CheckoutDraft(draftId, shopId, first(shopSnapshot.getString("name"), "Laundry shop"),
                    "AWAITING_PAYMENT", false, customerName, customerEmailValue, serviceId,
                    serviceSnapshot.getString("name"), billingType, quantity, unit, serviceSubtotal, addOnsSubtotal,
                    List.copyOf(addOnLines), total, "PHP", notes, expiresAt, createdAt, actorName, null, null,
                    null, null, null);
        });
        mirrorCheckoutDraft(created);
        return created;
    }

    public CheckoutDraft getMyActiveCheckoutDraft(FirebasePrincipal principal) {
        requireRole(principal, "CUSTOMER");
        String customerUserId = requireUserId(principal);
        Firestore db = firebase.firestore();
        DocumentReference lock = db.collection(CHECKOUT_DRAFT_LOCKS).document(customerUserId);
        DocumentSnapshot lockSnapshot = FirestoreSupport.await(lock.get());
        if (!lockSnapshot.exists()) return null;
        String draftId = lockSnapshot.getString("draftId");
        if (draftId == null || draftId.isBlank()) return null;
        DocumentReference draftRef = db.collection(CHECKOUT_DRAFTS).document(draftId);
        DocumentSnapshot draft = FirestoreSupport.await(draftRef.get());
        if (!draft.exists() || !customerUserId.equals(draft.getString("customerUserId"))) {
            releaseCheckoutDraftLockIfMatches(db, lock, customerUserId, draftId);
            return null;
        }
        CheckoutDraft current = maybeExpireCheckoutDraft(db, draftRef, draft);
        return isVisibleCheckoutDraftStatus(current.status()) ? current : null;
    }

    public CheckoutDraft getMyCheckoutDraft(FirebasePrincipal principal, String draftId) {
        requireRole(principal, "CUSTOMER");
        String customerUserId = requireUserId(principal);
        Firestore db = firebase.firestore();
        DocumentReference draftRef = db.collection(CHECKOUT_DRAFTS).document(requireId(draftId));
        DocumentSnapshot draft = FirestoreSupport.await(draftRef.get());
        requireCheckoutDraftForCustomer(draft, customerUserId);
        return maybeExpireCheckoutDraft(db, draftRef, draft);
    }

    public CheckoutDraft getCheckoutDraft(FirebasePrincipal principal, String draftId) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        Firestore db = firebase.firestore();
        DocumentReference draftRef = db.collection(CHECKOUT_DRAFTS).document(requireId(draftId));
        DocumentSnapshot draft = FirestoreSupport.await(draftRef.get());
        if (!draft.exists() || !shopId.equals(draft.getString("shopId")))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Checkout draft was not found in this shop.");
        return maybeExpireCheckoutDraft(db, draftRef, draft);
    }

    public CheckoutDraft cancelCheckoutDraft(FirebasePrincipal principal, String draftId) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        Firestore db = firebase.firestore();
        DocumentReference draftRef = db.collection(CHECKOUT_DRAFTS).document(requireId(draftId));
        DocumentReference shop = db.collection(SHOPS).document(shopId);
        String actorUid = principal.uid();
        String actorName = displayName(principal);
        CheckoutDraft cancelled = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop));
            requireActiveShop(shopSnapshot);
            DocumentSnapshot current = FirestoreSupport.await(tx.get(draftRef));
            requireCheckoutDraftOwned(current, shopId);
            String status = effectiveCheckoutDraftStatus(current);
            if ("COMPLETED".equals(status) || "CANCELLED".equals(status) || "EXPIRED".equals(status))
                return mapCheckoutDraft(current);
            if ("PAID".equals(status))
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Payment was already received. Create the order from this checkout instead.");
            clearCheckoutDraftLockInTransaction(tx, db, current);
            Map<String, Object> update = new HashMap<>();
            update.put("status", "CANCELLED");
            update.put("cancelReason", "STAFF_CANCELLED");
            update.put("cancelledAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            update.put("cancelledByUid", actorUid);
            update.put("cancelledByName", actorName);
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(draftRef, update);
            return mapCheckoutDraftWithStatus(current, "CANCELLED");
        });
        mirrorCheckoutDraft(cancelled);
        return cancelled;
    }

    public CheckoutDraft declineMyCheckoutDraft(FirebasePrincipal principal, String draftId) {
        requireRole(principal, "CUSTOMER");
        String customerUserId = requireUserId(principal);
        Firestore db = firebase.firestore();
        DocumentReference draftRef = db.collection(CHECKOUT_DRAFTS).document(requireId(draftId));
        CheckoutDraft declined = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot current = FirestoreSupport.await(tx.get(draftRef));
            requireCheckoutDraftForCustomer(current, customerUserId);
            String status = effectiveCheckoutDraftStatus(current);
            if ("CANCELLED".equals(status) || "EXPIRED".equals(status) || "COMPLETED".equals(status))
                return mapCheckoutDraft(current);
            if ("PAID".equals(status))
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This checkout was already paid. The shop will create your order.");
            clearCheckoutDraftLockInTransaction(tx, db, current);
            Map<String, Object> update = new HashMap<>();
            update.put("status", "CANCELLED");
            update.put("cancelReason", "CUSTOMER_DECLINED");
            update.put("cancelledAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            update.put("cancelledByUid", principal.uid());
            update.put("cancelledByName", displayName(principal, "Customer"));
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(draftRef, update);
            return mapCheckoutDraftWithStatus(current, "CANCELLED");
        });
        mirrorCheckoutDraft(declined);
        return declined;
    }

    public CheckoutDraftPayPalResult createMyCheckoutDraftPayPalOrder(FirebasePrincipal principal, String draftId,
            PayPalOrderRequest request) {
        requireRole(principal, "CUSTOMER");
        String customerUserId = requireUserId(principal);
        Firestore db = firebase.firestore();
        DocumentReference draftRef = db.collection(CHECKOUT_DRAFTS).document(requireId(draftId));
        DocumentSnapshot before = FirestoreSupport.await(draftRef.get());
        requireCheckoutDraftForCustomer(before, customerUserId);
        String shopId = before.getString("shopId");
        requireActiveShop(FirestoreSupport.await(db.collection(SHOPS).document(shopId).get()));
        CheckoutDraft current = maybeExpireCheckoutDraft(db, draftRef, before);
        if ("EXPIRED".equals(current.status()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This checkout expired before payment started. Ask the shop to create a new checkout.");
        if ("PAID".equals(current.status()) || "COMPLETED".equals(current.status()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This checkout is already paid.");
        if ("CANCELLED".equals(current.status()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This checkout was cancelled.");
        if (!List.of("AWAITING_PAYMENT", "PAYMENT_PENDING").contains(current.status()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This checkout cannot be paid.");
        String existingPaypalId = before.getString("paypalOrderId");
        String existingApprovalUrl = before.getString("approvalUrl");
        if ("PAYMENT_PENDING".equals(current.status()) && existingPaypalId != null && !existingPaypalId.isBlank()
                && existingApprovalUrl != null && !existingApprovalUrl.isBlank()) {
            return new CheckoutDraftPayPalResult(current, existingPaypalId, existingApprovalUrl);
        }

        BigDecimal total = decimal(before.get("totalPrice"));
        long amountCentavos = Money.toCentavos(total);
        if (amountCentavos < 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PayPal payments require a total of at least ₱1.00.");
        PayPalGateway.CreatedOrder created = gateway().createOrder(total, draftRef.getId(),
                first(before.getString("customerName"), "checkout"));
        if (created == null || created.id() == null || created.id().isBlank()
                || created.approvalUrl() == null || created.approvalUrl().isBlank()
                || created.amount() == null || Money.toCentavos(created.amount()) != amountCentavos
                || !"PHP".equalsIgnoreCase(created.currency())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "PayPal returned an order with an unexpected amount, currency, or approval URL.");
        }
        String requestId = request == null || request.clientRequestId() == null || request.clientRequestId().isBlank()
                ? UUID.randomUUID().toString() : validateClientRequestId(request.clientRequestId());
        CheckoutDraft updated = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot currentSnapshot = FirestoreSupport.await(tx.get(draftRef));
            requireCheckoutDraftForCustomer(currentSnapshot, customerUserId);
            String status = effectiveCheckoutDraftStatus(currentSnapshot);
            if ("PAID".equals(status)) return mapCheckoutDraft(currentSnapshot);
            if (!List.of("AWAITING_PAYMENT", "PAYMENT_PENDING").contains(status))
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The checkout changed before its PayPal order was created. Refresh and try again.");
            if (decimal(currentSnapshot.get("totalPrice")).compareTo(total) != 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The checkout amount changed before payment started. Refresh and try again.");
            Map<String, Object> update = new HashMap<>();
            update.put("status", "PAYMENT_PENDING");
            update.put("paypalOrderId", created.id());
            update.put("approvalUrl", created.approvalUrl());
            update.put("paymentAmountCentavos", amountCentavos);
            update.put("paypalClientRequestId", requestId);
            update.put("paypalOrderExpiresAt", java.util.Date.from(Instant.now().plus(PAYPAL_ORDER_TTL)));
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(draftRef, update);
            return mapCheckoutDraftWithStatus(currentSnapshot, "PAYMENT_PENDING");
        });
        mirrorCheckoutDraft(updated);
        return new CheckoutDraftPayPalResult(updated, created.id(), created.approvalUrl());
    }

    public CheckoutDraft captureMyCheckoutDraftPayPalOrder(FirebasePrincipal principal, String draftId,
            PayPalCaptureRequest request) {
        requireRole(principal, "CUSTOMER");
        String customerUserId = requireUserId(principal);
        return captureCheckoutDraftPayment(customerUserId, draftId, request);
    }

    public CheckoutDraftSyncResult syncMyCheckoutDraftPayPalPayment(FirebasePrincipal principal, String draftId) {
        requireRole(principal, "CUSTOMER");
        String customerUserId = requireUserId(principal);
        Firestore db = firebase.firestore();
        DocumentReference draftRef = db.collection(CHECKOUT_DRAFTS).document(requireId(draftId));
        DocumentSnapshot before = FirestoreSupport.await(draftRef.get());
        requireCheckoutDraftForCustomer(before, customerUserId);
        CheckoutDraft current = maybeExpireCheckoutDraft(db, draftRef, before);
        if (!"PAYMENT_PENDING".equals(current.status()))
            return new CheckoutDraftSyncResult(current.id(), current.status(), null);
        String paypalOrderId = before.getString("paypalOrderId");
        if (paypalOrderId == null || paypalOrderId.isBlank())
            return new CheckoutDraftSyncResult(current.id(), current.status(), null);
        PayPalGateway.OrderSnapshot snapshot = gateway().getOrder(paypalOrderId);
        String paypalStatus = snapshot == null || snapshot.status() == null
                ? "" : snapshot.status().trim().toUpperCase(Locale.ROOT);
        if ("COMPLETED".equals(paypalStatus)) {
            if (!matchesCheckoutDraftPayment(before, paypalOrderId, snapshot.amount(), snapshot.currency(), null))
                return new CheckoutDraftSyncResult(current.id(), current.status(), paypalStatus);
            CheckoutDraft paid = commitCheckoutDraftPaid(db, draftRef, customerUserId, paypalOrderId,
                    snapshot.amount(), snapshot.captureId());
            return new CheckoutDraftSyncResult(paid.id(), paid.status(), paypalStatus);
        }
        if ("APPROVED".equals(paypalStatus)) {
            PayPalGateway.CapturedOrder captured;
            try {
                captured = gateway().captureOrder(paypalOrderId);
            } catch (PayPalGateway.AlreadyCapturedException alreadyCaptured) {
                PayPalGateway.OrderSnapshot after = gateway().getOrder(paypalOrderId);
                if (after == null || !"COMPLETED".equalsIgnoreCase(after.status())
                        || !matchesCheckoutDraftPayment(before, paypalOrderId, after.amount(), after.currency(), null))
                    return new CheckoutDraftSyncResult(current.id(), current.status(), paypalStatus);
                captured = capturedOrderFromSnapshot(after, paypalOrderId);
                paypalStatus = "COMPLETED";
            }
            if (!matchesCheckoutDraftPayment(before, paypalOrderId, captured.amount(), captured.currency(), captured))
                return new CheckoutDraftSyncResult(current.id(), current.status(), captured.status());
            CheckoutDraft paid = commitCheckoutDraftPaid(db, draftRef, customerUserId, paypalOrderId,
                    captured.amount(), captured.captureId());
            return new CheckoutDraftSyncResult(paid.id(), paid.status(), "COMPLETED");
        }
        return new CheckoutDraftSyncResult(current.id(), current.status(), paypalStatus);
    }

    public OrderSummary createOrderFromCheckoutDraft(FirebasePrincipal principal, String draftId) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        Firestore db = firebase.firestore();
        DocumentReference draftRef = db.collection(CHECKOUT_DRAFTS).document(requireId(draftId));
        DocumentSnapshot draft = FirestoreSupport.await(draftRef.get());
        requireCheckoutDraftOwned(draft, shopId);
        if (!principal.uid().equals(draft.getString("createdByUid")))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the staff member who confirmed this checkout can create the order.");
        CheckoutDraft current = maybeExpireCheckoutDraft(db, draftRef, draft);
        if ("COMPLETED".equals(current.status())) {
            String orderId = current.orderId();
            if (orderId == null || orderId.isBlank())
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The checkout was completed without an order.");
            DocumentSnapshot existing = FirestoreSupport.await(db.collection(ORDERS).document(orderId).get());
            requireOwned(existing, shopId);
            return mapOrder(existing);
        }
        if (!"PAID".equals(current.status()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The customer payment has not been received yet.");
        String captureId = draft.getString("paypalCaptureId");
        String paypalOrderId = draft.getString("paypalOrderId");
        if (paypalOrderId == null || paypalOrderId.isBlank() || captureId == null || captureId.isBlank())
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The checkout is marked paid but its PayPal transaction is incomplete.");

        List<AddOnSelection> addOns = readCheckoutDraftAddOns(draft);
        String orderRequestId = UUID.nameUUIDFromBytes(
                ("checkout-draft:" + draftRef.getId()).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        CreateOrderRequest orderRequest = new CreateOrderRequest(
                first(draft.getString("customerName"), "Customer"),
                draft.getString("mobile") == null ? "" : draft.getString("mobile"),
                draft.getString("serviceId"),
                decimal(draft.get("quantity")),
                nullableDecimal(draft.get("actualWeightKg")),
                addOns,
                draft.getString("notes") == null ? "" : draft.getString("notes"),
                draft.getString("customerEmail"),
                "ONLINE", "PAY_NOW", orderRequestId);
        BigDecimal expectedTotal = decimal(draft.get("totalPrice"));
        OrderSummary created = create(principal, orderRequest, expectedTotal);
        if (created.totalPrice().compareTo(expectedTotal) != 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The order total does not match the paid checkout amount.");

        String orderId = created.id();
        String paymentRecordId = "checkout-" + draftRef.getId();
        OrderSummary paid = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot currentDraft = FirestoreSupport.await(tx.get(draftRef));
            DocumentSnapshot orderSnapshot = FirestoreSupport.await(tx.get(db.collection(ORDERS).document(orderId)));
            requireCheckoutDraftOwned(currentDraft, shopId);
            requireOwned(orderSnapshot, shopId);
            String draftStatus = effectiveCheckoutDraftStatus(currentDraft);
            if ("COMPLETED".equals(draftStatus)) return mapOrder(orderSnapshot);
            if (!"PAID".equals(draftStatus))
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The checkout payment is no longer marked paid.");
            if (!orderId.equals(currentDraft.getString("orderId"))
                    && currentDraft.getString("orderId") != null && !currentDraft.getString("orderId").isBlank())
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This checkout is already linked to a different order.");
            clearCheckoutDraftLockInTransaction(tx, db, currentDraft);
            if (!isPaid(orderSnapshot)) {
                Map<String, Object> orderUpdate = new HashMap<>();
                orderUpdate.put("paymentStatus", "PAID");
                orderUpdate.put("paymentMethod", "PAYPAL");
                orderUpdate.put("paidAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
                orderUpdate.put("paidByUid", "PAYPAL");
                orderUpdate.put("paidByName", "PayPal Sandbox");
                orderUpdate.put("paypalOrderId", paypalOrderId);
                orderUpdate.put("paypalCaptureId", captureId);
                orderUpdate.put("paymentAmountCentavos", Money.toCentavos(expectedTotal));
                orderUpdate.put("paymentOrderIdReference", draftRef.getId());
                orderUpdate.put("paymentRecordId", paymentRecordId);
                orderUpdate.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
                tx.update(db.collection(ORDERS).document(orderId), orderUpdate);
                Map<String, Object> payment = paymentRecord(shopId, orderId, expectedTotal, "PAYPAL", "PAID",
                        "PAYPAL", "PayPal Sandbox", paypalOrderId);
                payment.put("paypalOrderId", paypalOrderId);
                payment.put("externalPaymentId", captureId);
                payment.put("currency", "PHP");
                payment.put("amount", expectedTotal.doubleValue());
                payment.put("checkoutDraftId", draftRef.getId());
                tx.set(db.collection(PAYMENTS).document(paymentRecordId), payment);
            }
            Map<String, Object> draftUpdate = new HashMap<>();
            draftUpdate.put("status", "COMPLETED");
            draftUpdate.put("orderId", orderId);
            draftUpdate.put("orderCode", created.orderCode());
            draftUpdate.put("completedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            draftUpdate.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(draftRef, draftUpdate);
            return mapOrder(orderSnapshot);
        });
        OrderSummary latest = FirestoreSupport.await(db.collection(ORDERS).document(orderId).get()) instanceof DocumentSnapshot snapshot
                ? mapOrder(snapshot) : paid;
        mirrorOrderStatus(latest);
        return latest;
    }

    private CheckoutDraft captureCheckoutDraftPayment(String customerUserId, String draftId,
            PayPalCaptureRequest request) {
        String requestedPaypalOrderId = request == null || request.paypalOrderId() == null
                || request.paypalOrderId().isBlank() ? null : request.paypalOrderId().trim();
        Firestore db = firebase.firestore();
        DocumentReference draftRef = db.collection(CHECKOUT_DRAFTS).document(requireId(draftId));
        DocumentSnapshot before = FirestoreSupport.await(draftRef.get());
        requireCheckoutDraftForCustomer(before, customerUserId);
        String paypalOrderId = before.getString("paypalOrderId");
        CheckoutDraft current = maybeExpireCheckoutDraft(db, draftRef, before);
        if ("PAID".equals(current.status()) || "COMPLETED".equals(current.status())) return current;
        if ("CANCELLED".equals(current.status()) || "EXPIRED".equals(current.status()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This checkout is no longer active.");
        if (!"PAYMENT_PENDING".equals(current.status()) || paypalOrderId == null || paypalOrderId.isBlank())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This checkout has no pending PayPal payment.");
        if (requestedPaypalOrderId != null && !requestedPaypalOrderId.equals(paypalOrderId))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The PayPal order ID does not belong to this checkout.");
        PayPalGateway.CapturedOrder captured;
        try {
            captured = gateway().captureOrder(paypalOrderId);
        } catch (PayPalGateway.AlreadyCapturedException alreadyCaptured) {
            PayPalGateway.OrderSnapshot snapshot = gateway().getOrder(paypalOrderId);
            if (snapshot == null || !"COMPLETED".equalsIgnoreCase(snapshot.status()))
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "PayPal already captured this payment. Refresh the checkout to see its status.");
            captured = capturedOrderFromSnapshot(snapshot, paypalOrderId);
        }
        if (!matchesCheckoutDraftPayment(before, paypalOrderId, captured.amount(), captured.currency(), captured))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "PayPal has not completed a payment matching this checkout's currency and total amount.");
        return commitCheckoutDraftPaid(db, draftRef, customerUserId, paypalOrderId, captured.amount(),
                captured.captureId());
    }

    private CheckoutDraft commitCheckoutDraftPaid(Firestore db, DocumentReference draftRef, String customerUserId,
            String paypalOrderId, BigDecimal amount, String captureId) {
        CheckoutDraft paid = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot current = FirestoreSupport.await(tx.get(draftRef));
            requireCheckoutDraftForCustomer(current, customerUserId);
            String status = effectiveCheckoutDraftStatus(current);
            if ("PAID".equals(status)) return mapCheckoutDraft(current);
            if ("COMPLETED".equals(status)) return mapCheckoutDraft(current);
            if (!"PAYMENT_PENDING".equals(status)
                    || !paypalOrderId.equals(current.getString("paypalOrderId"))
                    || !matchesCheckoutDraftPayment(current, paypalOrderId, amount, "PHP", null))
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The pending payment changed before capture. Refresh the checkout.");
            Map<String, Object> update = new HashMap<>();
            update.put("status", "PAID");
            update.put("paidAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            update.put("paypalCaptureId", captureId);
            update.put("paidByUid", "PAYPAL");
            update.put("paidByName", "PayPal Sandbox");
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(draftRef, update);
            return mapCheckoutDraftWithStatus(current, "PAID");
        });
        mirrorCheckoutDraft(paid);
        return paid;
    }

    private CheckoutDraft maybeExpireCheckoutDraft(Firestore db, DocumentReference draftRef, DocumentSnapshot draft) {
        if (!draft.exists() || !"AWAITING_PAYMENT".equals(draft.getString("status"))) return mapCheckoutDraft(draft);
        Instant expiresAt = instant(draft.get("expiresAt"));
        if (expiresAt == null || Instant.now().isBefore(expiresAt)) return mapCheckoutDraft(draft);
        CheckoutDraft expired = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot current = FirestoreSupport.await(tx.get(draftRef));
            if (!current.exists() || !"AWAITING_PAYMENT".equals(current.getString("status")))
                return mapCheckoutDraft(current);
            Instant currentExpiry = instant(current.get("expiresAt"));
            if (currentExpiry != null && Instant.now().isBefore(currentExpiry)) return mapCheckoutDraft(current);
            clearCheckoutDraftLockInTransaction(tx, db, current);
            Map<String, Object> update = new HashMap<>();
            update.put("status", "EXPIRED");
            update.put("expiredAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(draftRef, update);
            return mapCheckoutDraftWithStatus(current, "EXPIRED");
        });
        mirrorCheckoutDraft(expired);
        return expired;
    }

    private static boolean matchesCheckoutDraftPayment(DocumentSnapshot draft, String paypalOrderId,
            BigDecimal amount, String currency, PayPalGateway.CapturedOrder captured) {
        if (paypalOrderId == null || paypalOrderId.isBlank()) return false;
        if (currency == null || !"PHP".equalsIgnoreCase(currency)) return false;
        if (amount == null) return false;
        if (captured != null && captured.id() != null && !captured.id().isBlank()
                && !paypalOrderId.equals(captured.id())) return false;
        long draftCentavos = Money.toCentavos(decimal(draft.get("totalPrice")));
        Long storedCentavos = draft.getLong("paymentAmountCentavos");
        long capturedCentavos = Money.toCentavos(amount);
        return capturedCentavos == draftCentavos
                && (storedCentavos == null || storedCentavos.longValue() == capturedCentavos);
    }

    private static void requireCheckoutDraftOwned(DocumentSnapshot draft, String shopId) {
        if (!draft.exists() || !shopId.equals(draft.getString("shopId")))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Checkout draft was not found in this shop.");
    }

    private static void requireCheckoutDraftForCustomer(DocumentSnapshot draft, String customerUserId) {
        if (!draft.exists() || !customerUserId.equals(draft.getString("customerUserId")))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Checkout draft was not found.");
    }

    private static boolean isActiveCheckoutDraftStatus(String status) {
        return "AWAITING_PAYMENT".equals(status) || "PAYMENT_PENDING".equals(status) || "PAID".equals(status);
    }

    private static boolean isVisibleCheckoutDraftStatus(String status) {
        return isActiveCheckoutDraftStatus(status);
    }

    private static String effectiveCheckoutDraftStatus(DocumentSnapshot draft) {
        String status = draft.getString("status");
        if (status == null || status.isBlank()) return "AWAITING_PAYMENT";
        if ("AWAITING_PAYMENT".equals(status)) {
            Instant expiresAt = instant(draft.get("expiresAt"));
            if (expiresAt != null && Instant.now().isAfter(expiresAt)) return "EXPIRED";
        }
        return status;
    }

    private static List<AddOnSelection> readCheckoutDraftAddOns(DocumentSnapshot draft) {
        Object raw = draft.get("addOns");
        if (!(raw instanceof List<?> rows)) return List.of();
        List<AddOnSelection> selections = new ArrayList<>();
        for (Object row : rows) {
            if (!(row instanceof Map<?, ?> line)) continue;
            Object id = line.get("id");
            Object quantity = line.get("quantity");
            if (id instanceof String text && !text.isBlank() && quantity instanceof Number number)
                selections.add(new AddOnSelection(text, number.intValue()));
        }
        return List.copyOf(selections);
    }

    private static CheckoutDraft mapCheckoutDraft(DocumentSnapshot draft) {
        String status = effectiveCheckoutDraftStatus(draft);
        List<CheckoutDraftLine> addOns = new ArrayList<>();
        Object rawAddOns = draft.get("addOns");
        if (rawAddOns instanceof List<?> rows) {
            for (Object row : rows) {
                if (!(row instanceof Map<?, ?> line)) continue;
                Object quantity = line.get("quantity");
                addOns.add(new CheckoutDraftLine(
                        line.get("id") instanceof String id ? id : null,
                        line.get("name") instanceof String name ? name : null,
                        line.get("unit") instanceof String unit ? unit : null,
                        nullableDecimal(line.get("unitPrice")),
                        quantity instanceof Number number ? number.intValue() : 0,
                        nullableDecimal(line.get("lineTotal"))));
            }
        }
        Instant createdAt = instant(draft.get("createdAt"));
        return new CheckoutDraft(
                draft.getId(),
                draft.getString("shopId"),
                draft.getString("shopName"),
                status,
                "EXPIRED".equals(status),
                draft.getString("customerName"),
                draft.getString("customerEmail"),
                draft.getString("serviceId"),
                draft.getString("serviceName"),
                draft.getString("billingType"),
                decimal(draft.get("quantity")),
                first(draft.getString("quantityUnit"), draft.getString("unit")),
                decimal(draft.get("serviceSubtotal")),
                decimal(draft.get("addOnsSubtotal")),
                List.copyOf(addOns),
                decimal(draft.get("totalPrice")),
                first(draft.getString("currency"), "PHP"),
                draft.getString("notes"),
                instant(draft.get("expiresAt")),
                createdAt == null ? Instant.now() : createdAt,
                draft.getString("createdByName"),
                draft.getString("paypalOrderId"),
                draft.getString("approvalUrl"),
                instant(draft.get("paidAt")),
                draft.getString("orderId"),
                draft.getString("orderCode"));
    }

    private static CheckoutDraft mapCheckoutDraftWithStatus(DocumentSnapshot draft, String status) {
        CheckoutDraft mapped = mapCheckoutDraft(draft);
        return new CheckoutDraft(mapped.id(), mapped.shopId(), mapped.shopName(), status,
                "EXPIRED".equals(status), mapped.customerName(), mapped.customerEmail(), mapped.serviceId(),
                mapped.serviceName(), mapped.billingType(), mapped.quantity(), mapped.unit(), mapped.serviceSubtotal(),
                mapped.addOnsSubtotal(), mapped.addOns(), mapped.totalPrice(), mapped.currency(), mapped.notes(),
                mapped.expiresAt(), mapped.createdAt(), mapped.createdByName(), mapped.paypalOrderId(),
                mapped.approvalUrl(), mapped.paidAt(), mapped.orderId(), mapped.orderCode());
    }

    private void mirrorCheckoutDraft(CheckoutDraft draft) {
        if (draft == null || draft.id() == null || draft.shopId() == null) return;
        try {
            var database = firebase.realtimeDatabase();
            if (database == null) return;
            String status = draft.status();
            boolean terminal = "COMPLETED".equals(status) || "CANCELLED".equals(status) || "EXPIRED".equals(status);
            String customerUid = draft.customerEmail() == null ? null : checkoutDraftCustomerUid(draft.id());
            if (terminal) {
                if (customerUid != null && !customerUid.isBlank())
                    database.getReference("checkoutDrafts").child("customers").child(customerUid)
                            .child(draft.id()).removeValueAsync();
                database.getReference("checkoutDrafts").child("shops").child(draft.shopId())
                        .child(draft.id()).removeValueAsync();
                return;
            }
            Map<String, Object> shopValues = new HashMap<>();
            shopValues.put("draftId", draft.id());
            shopValues.put("shopId", draft.shopId());
            shopValues.put("customerName", draft.customerName());
            shopValues.put("status", status);
            shopValues.put("totalPrice", draft.totalPrice() == null ? null : draft.totalPrice().doubleValue());
            shopValues.put("expiresAt", draft.expiresAt() == null ? null : draft.expiresAt().toEpochMilli());
            shopValues.put("updatedAt", com.google.firebase.database.ServerValue.TIMESTAMP);
            database.getReference("checkoutDrafts").child("shops").child(draft.shopId())
                    .child(draft.id()).setValueAsync(shopValues);
            if (customerUid != null && !customerUid.isBlank()) {
                Map<String, Object> customerValues = new HashMap<>(shopValues);
                customerValues.put("shopName", draft.shopName());
                customerValues.put("status", status);
                database.getReference("checkoutDrafts").child("customers").child(customerUid)
                        .child(draft.id()).setValueAsync(customerValues);
            }
        } catch (RuntimeException exception) {
            log.warn("Could not mirror checkout draft {} to Realtime Database ({}).", draft.id(),
                    exception.getClass().getSimpleName());
        }
    }

    private String checkoutDraftCustomerUid(String draftId) {
        try {
            DocumentSnapshot draft = FirestoreSupport.await(firebase.firestore()
                    .collection(CHECKOUT_DRAFTS).document(draftId).get());
            return draft.getString("customerUid");
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private void clearCheckoutDraftLockInTransaction(com.google.cloud.firestore.Transaction tx, Firestore db,
            DocumentSnapshot draft) {
        String customerUserId = draft.getString("customerUserId");
        if (customerUserId == null || customerUserId.isBlank()) return;
        DocumentReference lock = db.collection(CHECKOUT_DRAFT_LOCKS).document(customerUserId);
        DocumentSnapshot lockSnapshot = FirestoreSupport.await(tx.get(lock));
        if (lockSnapshot.exists() && draft.getId().equals(lockSnapshot.getString("draftId"))) tx.delete(lock);
    }

    private void releaseCheckoutDraftLockIfMatches(Firestore db, DocumentReference lock, String customerUserId,
            String draftId) {
        try {
            FirestoreSupport.transact(db, tx -> {
                DocumentSnapshot snapshot = FirestoreSupport.await(tx.get(lock));
                if (snapshot.exists() && customerUserId.equals(snapshot.getString("customerUserId"))
                        && draftId.equals(snapshot.getString("draftId"))) tx.delete(lock);
                return null;
            });
        } catch (RuntimeException exception) {
            log.warn("Could not clear checkout draft lock for customer {}.", customerUserId);
        }
    }

    public OrderSummary changePrice(FirebasePrincipal principal, String orderId, PriceChangeRequest request) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        String id = requireId(orderId);
        BigDecimal newPrice = validatePrice(request == null ? null : request.totalPrice());
        Firestore db = firebase.firestore();
        DocumentReference shop = db.collection(SHOPS).document(shopId);
        DocumentReference order = db.collection(ORDERS).document(id);
        DocumentReference log = order.collection(PRICE_LOG).document();
        String changedByUid = principal.uid();
        String changedByName = displayName(principal);
        OrderSummary updated = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop));
            DocumentSnapshot current = FirestoreSupport.await(tx.get(order));
            requireActiveShop(shopSnapshot);
            requireVisible(current, shopId);
            if (isPaymentLocked(current)) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cancel the pending payment link or record its payment before changing the price.");
            BigDecimal previousPrice = orderPrice(current);
            tx.update(order, Map.of("totalPriceCentavos", Money.toCentavos(newPrice),
                    "totalPrice", com.google.cloud.firestore.FieldValue.delete(),
                    "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            tx.create(log, priceHistoryValues(previousPrice, newPrice, changedByUid, changedByName));
            return replacePrice(mapOrder(current), newPrice);
        });
        mirrorOrderStatus(updated);
        return updated;
    }

    public OrderSummary updateOrder(FirebasePrincipal principal, String orderId, UpdateOrderRequest request) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        String id = requireId(orderId);
        if (request == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Order details are required.");
        String customerName = request.customerName() == null ? "" : request.customerName().trim();
        if (customerName.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Customer name is required.");
        String mobile = normalizeMobile(request.mobile());
        if (mobile.length() < 7 || mobile.length() > 15)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid mobile number with 7 to 15 digits.");
        String serviceId = requireId(request.serviceId());
        BigDecimal quantity = validateKilos(request.quantity());
        BigDecimal actualWeightKg = validateActualWeight(request.actualWeightKg());
        List<AddOnSelection> requestedAddOns = request.addOns() == null ? List.of() : new ArrayList<>(request.addOns());
        validateAddOnSelections(requestedAddOns);
        String notes = request.notes() == null ? "" : request.notes().trim();
        Firestore db = firebase.firestore();
        DocumentReference shop = db.collection(SHOPS).document(shopId);
        DocumentReference order = db.collection(ORDERS).document(id);
        DocumentReference service = db.collection(SERVICES).document(serviceId);
        DocumentReference priceHistory = order.collection(PRICE_LOG).document();
        DocumentReference audit = order.collection(AUDIT_LOG).document();
        String changedByUid = principal.uid();
        String changedByName = displayName(principal);
        OrderSummary updated = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop));
            DocumentSnapshot current = FirestoreSupport.await(tx.get(order));
            requireActiveShop(shopSnapshot);
            requireVisible(current, shopId);
            requireOrderMutable(current);
            DocumentSnapshot serviceSnapshot = FirestoreSupport.await(tx.get(service));
            requireActiveService(serviceSnapshot, shopId);
            if ((serviceSnapshot.getString("billingType") == null || serviceSnapshot.getString("billingType").isBlank())
                    && (serviceSnapshot.getString("unit") == null || serviceSnapshot.getString("unit").isBlank()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has no billing unit. Update the service before saving the order.");
            String billingType = OrderPricing.billingType(serviceSnapshot.getString("billingType"), serviceSnapshot.getString("unit"));
            if (!List.of("PER_KG", "PER_LOAD", "PER_PIECE", "FLAT").contains(billingType))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has an unsupported billing type.");
            OrderPricing.validateQuantity(billingType, quantity);
            if (actualWeightKg != null && !"PER_LOAD".equals(billingType))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Actual weight is only available for per-load services.");
            BigDecimal serviceUnitPrice = requireCatalogPrice(serviceSnapshot.get("pricePerUnit"), "Service");
            BigDecimal capacityKg = OrderPricing.decimal(serviceSnapshot.get("capacityKg"));
            BigDecimal minimumKg = OrderPricing.decimal(serviceSnapshot.get("minimumKg"));
            if (capacityKg != null && (capacityKg.compareTo(BigDecimal.ZERO) <= 0 || capacityKg.compareTo(MAX_KILOS) > 0 || capacityKg.scale() > 2))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has an invalid load capacity.");
            if (minimumKg != null && (minimumKg.compareTo(BigDecimal.ZERO) <= 0 || minimumKg.compareTo(MAX_KILOS) > 0 || minimumKg.scale() > 2))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has an invalid minimum weight.");
            if (!"PER_KG".equals(billingType)) minimumKg = null;
            if (actualWeightKg != null && capacityKg != null
                    && actualWeightKg.compareTo(capacityKg.multiply(quantity)) > 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Actual weight exceeds the selected service's combined load capacity.");
            String unit = OrderPricing.unit(billingType);
            BigDecimal serviceSubtotal = OrderPricing.serviceSubtotal(billingType, serviceUnitPrice, quantity, minimumKg);
            Map<String, Integer> previousAddOns = addOnCounts(current.get("addOns"));
            Map<String, Integer> requestedCounts = new HashMap<>();
            for (AddOnSelection selection : requestedAddOns) requestedCounts.merge(selection.addOnId(), selection.quantity(), Integer::sum);
            java.util.Set<String> addOnIds = new java.util.LinkedHashSet<>(previousAddOns.keySet());
            addOnIds.addAll(requestedCounts.keySet());
            Map<String, DocumentReference> addOnReferences = new HashMap<>();
            Map<String, DocumentSnapshot> addOnSnapshots = new HashMap<>();
            for (String addOnId : addOnIds) {
                DocumentReference addOnRef = db.collection("addOns").document(addOnId);
                addOnReferences.put(addOnId, addOnRef);
                addOnSnapshots.put(addOnId, FirestoreSupport.await(tx.get(addOnRef)));
            }
            List<OrderAddOnLine> addOnLines = new ArrayList<>();
            List<Map<String, Object>> addOnValues = new ArrayList<>();
            BigDecimal addOnsSubtotal = BigDecimal.ZERO.setScale(2);
            for (AddOnSelection selected : requestedAddOns) {
                DocumentSnapshot addOnSnapshot = addOnSnapshots.get(selected.addOnId());
                requireActiveAddOn(addOnSnapshot, shopId);
                ShopAddOnCatalog.AddOn addOn = ShopAddOnCatalog.map(addOnSnapshot);
                BigDecimal addOnPrice = OrderPricing.money(addOn.addOnPrice());
                BigDecimal lineTotal = OrderPricing.lineTotal(addOnPrice, BigDecimal.valueOf(selected.quantity()));
                addOnLines.add(new OrderAddOnLine(addOn.id(), addOn.itemName(), addOn.unit(), addOnPrice,
                        selected.quantity(), lineTotal));
                Map<String, Object> line = new HashMap<>();
                line.put("id", addOn.id()); line.put("name", addOn.itemName()); line.put("unit", addOn.unit());
                line.put("unitPrice", addOnPrice.doubleValue()); line.put("quantity", selected.quantity());
                line.put("lineTotal", lineTotal.doubleValue());
                line.put("trackStock", addOn.trackStock()); line.put("stockDeductionPerUnit", addOn.stockDeductionPerUnit());
                addOnValues.add(line);
                addOnsSubtotal = addOnsSubtotal.add(lineTotal).setScale(2, RoundingMode.HALF_UP);
            }
            Map<String, Integer> stockUpdates = new HashMap<>();
            for (String addOnId : addOnIds) {
                DocumentSnapshot addOnSnapshot = addOnSnapshots.get(addOnId);
                if (addOnSnapshot == null || !addOnSnapshot.exists()) continue;
                ShopAddOnCatalog.AddOn addOn = ShopAddOnCatalog.map(addOnSnapshot);
                if (!addOn.trackStock()) continue;
                if (addOn.stockOnHand() == null || addOn.stockOnHand() < 0) {
                    if (requestedCounts.containsKey(addOnId))
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock tracking is enabled but stock is unavailable for " + addOn.itemName() + ".");
                    continue;
                }
                long previousDeduction = (long) addOn.stockDeductionPerUnit() * previousAddOns.getOrDefault(addOnId, 0);
                long nextDeduction = (long) addOn.stockDeductionPerUnit() * requestedCounts.getOrDefault(addOnId, 0);
                long available = addOn.stockOnHand() + previousDeduction - nextDeduction;
                if (available < 0)
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient stock for " + addOn.itemName()
                            + ". Available: " + (addOn.stockOnHand() + previousDeduction) + ".");
                if (previousDeduction != nextDeduction) stockUpdates.put(addOnId, Math.toIntExact(available));
            }
            BigDecimal total = serviceSubtotal.add(addOnsSubtotal).setScale(2, RoundingMode.HALF_UP);
            if (total.compareTo(MAX_PRICE) > 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Computed order total exceeds PHP 999999.99.");
            OrderSummary previous = mapOrder(current);
            BigDecimal previousTotal = previous.totalPrice();
            String serviceName = serviceSnapshot.getString("name");
            Map<String, Object> serviceValues = new HashMap<>();
            serviceValues.put("id", serviceId); serviceValues.put("name", serviceName);
            serviceValues.put("category", first(serviceSnapshot.getString("category"), "Other"));
            serviceValues.put("billingType", billingType); serviceValues.put("unitPrice", serviceUnitPrice.doubleValue());
            serviceValues.put("capacityKg", capacityKg == null ? null : capacityKg.doubleValue());
            serviceValues.put("minimumKg", minimumKg == null ? null : minimumKg.doubleValue());
            serviceValues.put("notes", first(serviceSnapshot.getString("notes"), ""));
            Map<String, Object> changes = new HashMap<>();
            changes.put("customerName", customerName);
            changes.put("mobile", mobile);
            changes.put("serviceId", serviceId);
            changes.put("serviceName", serviceName);
            changes.put("service", serviceValues);
            changes.put("quantity", quantity.doubleValue());
            changes.put("quantityUnit", unit);
            changes.put("unit", unit);
            changes.put("kilos", "PER_KG".equals(billingType)
                    ? quantity.doubleValue() : com.google.cloud.firestore.FieldValue.delete());
            changes.put("actualWeightKg", actualWeightKg == null
                    ? com.google.cloud.firestore.FieldValue.delete() : actualWeightKg.doubleValue());
            changes.put("billedWeightKg", "PER_KG".equals(billingType) && minimumKg != null && minimumKg.compareTo(quantity) > 0
                    ? minimumKg.doubleValue() : com.google.cloud.firestore.FieldValue.delete());
            changes.put("addOns", List.copyOf(addOnValues));
            changes.put("serviceSubtotal", serviceSubtotal.doubleValue());
            changes.put("addOnsSubtotal", addOnsSubtotal.doubleValue());
            changes.put("total", total.doubleValue());
            changes.put("totalPriceCentavos", Money.toCentavos(total));
            changes.put("totalPrice", com.google.cloud.firestore.FieldValue.delete());
            changes.put("notes", notes);
            changes.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            for (Map.Entry<String, Integer> stock : stockUpdates.entrySet())
                tx.update(addOnReferences.get(stock.getKey()), Map.of("stockOnHand", stock.getValue(),
                        "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            tx.update(order, changes);
            if (previousTotal == null || previousTotal.compareTo(total) != 0)
                tx.create(priceHistory, priceHistoryValues(previousTotal, total, changedByUid, changedByName));
            tx.create(audit, auditValues("EDIT", changedByUid, changedByName, "",
                    auditChanges(previous, customerName, mobile, serviceId, serviceName, unit, quantity,
                            actualWeightKg, addOnSummary(current.get("addOns")), addOnSummary(addOnValues), notes, total)));
            return new OrderSummary(previous.id(), previous.shopId(), previous.orderCode(), customerName, mobile,
                    previous.customerUserId(), serviceId, serviceName, quantity, total, notes, previous.stage(),
                    previous.createdAt(), previous.createdBy(), previous.paymentStatus(), previous.paymentMethod(),
                    previous.paidAt(), previous.paidByUid(), previous.paidByName(), previous.paymentLinkId(),
                    previous.paymentLinkUrl(), previous.paymentAmountCentavos(), previous.paymentOrderIdReference(),
                    unit, previous.paymentMethodPreference(), previous.paymentTiming(), billingType, actualWeightKg);
        });
        mirrorOrderStatus(updated);
        return updated;
    }

    public OrderSummary deleteOrder(FirebasePrincipal principal, String orderId, DeleteOrderRequest request) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        String id = requireId(orderId);
        String reason = request == null || request.reason() == null ? "" : request.reason().trim();
        if (reason.length() > 300)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The deletion reason must be 300 characters or fewer.");
        Firestore db = firebase.firestore();
        DocumentReference shop = db.collection(SHOPS).document(shopId);
        DocumentReference order = db.collection(ORDERS).document(id);
        DocumentReference audit = order.collection(AUDIT_LOG).document();
        String changedByUid = principal.uid();
        String changedByName = displayName(principal);
        OrderSummary deleted = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop));
            DocumentSnapshot current = FirestoreSupport.await(tx.get(order));
            requireActiveShop(shopSnapshot);
            requireVisible(current, shopId);
            requireOrderMutable(current);
            Map<String, Object> values = new HashMap<>();
            values.put("deletedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            values.put("deletedBy", changedByUid);
            values.put("deletedByName", changedByName);
            values.put("deletionReason", reason);
            values.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(order, values);
            tx.create(audit, auditValues("DELETE", changedByUid, changedByName, reason, List.of()));
            return mapOrder(current);
        });
        removeOrderStatus(id);
        return deleted;
    }

    public OrderSummary recordCashPayment(FirebasePrincipal principal, String orderId) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        String id = requireId(orderId);
        Firestore db = firebase.firestore();
        DocumentReference shop = db.collection(SHOPS).document(shopId);
        DocumentReference order = db.collection(ORDERS).document(id);
        DocumentReference paymentRef = db.collection(PAYMENTS).document("cash-" + id);
        String paidByUid = principal.uid();
        String paidByName = displayName(principal);
        Instant paidAt = Instant.now();
        DocumentSnapshot before = FirestoreSupport.await(order.get());
        requireVisible(before, shopId);
        requireActiveShop(FirestoreSupport.await(shop.get()));
        if (isPaid(before)) {
            if ("CASH".equals(before.getString("paymentMethod"))) return mapOrder(before);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is already paid online.");
        }
        if (paymentMethodPreference(before) != null && !"CASH".equals(paymentMethodPreference(before)))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is configured for online payment.");
        requirePaymentTiming(before);
        String pendingLinkId = "PENDING".equals(paymentStatus(before)) ? before.getString("paymentLinkId") : null;
        OrderSummary result = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop));
            DocumentSnapshot current = FirestoreSupport.await(tx.get(order));
            DocumentSnapshot existingCashPayment = FirestoreSupport.await(tx.get(paymentRef));
            requireActiveShop(shopSnapshot);
            requireVisible(current, shopId);
            if (isPaid(current)) {
                if ("CASH".equals(current.getString("paymentMethod"))) return mapOrder(current);
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is already paid.");
            }
            if (paymentMethodPreference(current) != null && !"CASH".equals(paymentMethodPreference(current)))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is configured for online payment.");
            requirePaymentTiming(current);
            if (existingCashPayment.exists()) throw new ResponseStatusException(HttpStatus.CONFLICT, "A cash payment record already exists for this unpaid order; reconcile it before retrying.");
            if ("PENDING".equals(paymentStatus(current)) && !java.util.Objects.equals(pendingLinkId, current.getString("paymentLinkId")))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The pending online payment changed. Refresh the order and try again.");
            Map<String, Object> update = new HashMap<>();
            update.put("paymentStatus", "PAID");
            update.put("paymentMethod", "CASH");
            update.put("paidAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            update.put("paidByUid", paidByUid);
            update.put("paidByName", paidByName);
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            clearOnlineLink(update);
            tx.update(order, update);
            if (current.getString("paymentRecordId") != null)
                tx.update(db.collection(PAYMENTS).document(current.getString("paymentRecordId")), Map.of(
                        "status", "SUPERSEDED", "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            tx.create(paymentRef, paymentRecord(shopId, id, orderPrice(current), "CASH", "PAID", paidByUid, paidByName, null));
            return withPayment(mapOrder(current), "PAID", "CASH", paidAt, paidByUid, paidByName);
        });
        mirrorOrderStatus(result);
        return result;
    }

    private static final Duration PAYPAL_ORDER_TTL = Duration.ofMinutes(150);

    private enum PayPalCallerScope { STAFF, CUSTOMER, PUBLIC }

    private record PendingPayPalCandidate(OrderSummary order, String paypalOrderId, String approvalUrl, boolean expiredLocally) {}

    public PayPalOrderResult createPayPalOrder(FirebasePrincipal principal, String orderId, PayPalOrderRequest request) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        return createPayPalOrderForTarget(PayPalCallerScope.STAFF, shopId, null, requireId(orderId),
                principal.uid(), displayName(principal), request);
    }

    /** Convenience overload for in-process callers. */
    public PayPalOrderResult createPayPalOrder(FirebasePrincipal principal, String orderId) {
        return createPayPalOrder(principal, orderId, new PayPalOrderRequest(UUID.randomUUID().toString()));
    }

    public PayPalOrderResult createCustomerPayPalOrder(FirebasePrincipal principal, String orderId, PayPalOrderRequest request) {
        requireRole(principal, "CUSTOMER");
        String userId = requireUserId(principal);
        return createPayPalOrderForTarget(PayPalCallerScope.CUSTOMER, null, userId, requireId(orderId),
                principal.uid(), displayName(principal, "Customer"), request);
    }

    public PayPalOrderResult createPublicPayPalOrder(String orderId, PayPalOrderRequest request) {
        return createPayPalOrderForTarget(PayPalCallerScope.PUBLIC, null, null, requireId(orderId),
                "WALKIN", "Walk-in customer", request);
    }

    private PayPalOrderResult createPayPalOrderForTarget(
            PayPalCallerScope scope, String expectedShopId, String expectedCustomerUserId,
            String id, String actorUid, String actorName, PayPalOrderRequest request) {
        String rawRequestId = request == null ? null : request.clientRequestId();
        String clientRequestId = rawRequestId == null || rawRequestId.isBlank()
                ? UUID.randomUUID().toString()
                : validateClientRequestId(rawRequestId);
        Firestore db = firebase.firestore();
        DocumentReference order = db.collection(ORDERS).document(id);
        var requestCollection = order.collection("paymentLinkRequests");
        DocumentReference requestKey = requestCollection == null ? null : requestCollection.document(clientRequestId);

        DocumentSnapshot snapshot = FirestoreSupport.await(order.get());
        String resolvedShopId = verifyOrderAccessAndActiveShop(db, snapshot, scope, expectedShopId, expectedCustomerUserId);
        DocumentReference shop = db.collection(SHOPS).document(resolvedShopId);

        Instant now = Instant.now();
        PendingPayPalCandidate existingPending = acquireOrInspectPayPalOrder(
                db, shop, order, requestKey, scope, resolvedShopId, expectedCustomerUserId, id, now, false);

        boolean replacingExpiredPending = false;
        if (existingPending != null) {
            boolean inactive = existingPending.expiredLocally()
                    || isPayPalOrderInactive(gateway().getOrderStatus(existingPending.paypalOrderId()));
            if (!inactive) {
                return new PayPalOrderResult(existingPending.order(), existingPending.paypalOrderId(), existingPending.approvalUrl());
            }
            replacingExpiredPending = true;
            acquireOrInspectPayPalOrder(
                    db, shop, order, requestKey, scope, resolvedShopId, expectedCustomerUserId, id, now, true);
        }

        try {
            DocumentSnapshot initialOrder = FirestoreSupport.await(order.get());
            BigDecimal total = orderPrice(initialOrder);
            long amountCentavos = Money.toCentavos(total);
            PayPalGateway.CreatedOrder created = gateway().createOrder(total, id, initialOrder.getString("orderCode"));
            if (created == null || created.id() == null || created.id().isBlank()
                    || created.approvalUrl() == null || created.approvalUrl().isBlank()
                    || created.amount() == null || Money.toCentavos(created.amount()) != amountCentavos
                    || !"PHP".equalsIgnoreCase(created.currency())) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "PayPal returned an order with an unexpected amount, currency, or approval URL.");
            }
            DocumentReference payment = db.collection(PAYMENTS).document("online-" + clientRequestId);
            String paymentRecordId = payment.getId();
            Instant expiresAt = Instant.now().plus(PAYPAL_ORDER_TTL);
            final boolean allowReplacePending = replacingExpiredPending;
            OrderSummary updated = FirestoreSupport.transact(db, tx -> {
                DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop));
                DocumentSnapshot current = FirestoreSupport.await(tx.get(order));
                DocumentSnapshot requestSnapshot = requestKey == null ? null : FirestoreSupport.await(tx.get(requestKey));
                requireActiveShop(shopSnapshot);
                verifyOrderAccess(current, scope, resolvedShopId, expectedCustomerUserId);
                String currentStatus = paymentStatus(current);
                if (requestSnapshot != null && requestSnapshot.exists() && "COMPLETED".equals(requestSnapshot.getString("status"))) {
                    String cachedId = firstNonBlank(requestSnapshot.getString("paypalOrderId"), requestSnapshot.getString("paymentLinkId"));
                    String currentPaypalId = firstNonBlank(current.getString("paypalOrderId"), current.getString("paymentLinkId"));
                    if ("PENDING".equals(currentStatus) && cachedId.equals(currentPaypalId)) {
                        return mapOrder(current);
                    }
                }
                if (paymentMethodPreference(current) != null && !"ONLINE".equals(paymentMethodPreference(current)))
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is no longer configured for online payment.");
                requirePaymentTiming(current);
                boolean canCommit = "UNPAID".equals(currentStatus) || (allowReplacePending && "PENDING".equals(currentStatus));
                if (!canCommit || orderPrice(current).compareTo(total) != 0)
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "The order changed before its PayPal order was created. Refresh and try again.");
                String previousRecordId = "PENDING".equals(currentStatus) ? current.getString("paymentRecordId") : null;
                Map<String, Object> values = new HashMap<>();
                values.put("paymentStatus", "PENDING");
                values.put("paymentMethod", "PAYPAL");
                values.put("paypalOrderId", created.id());
                values.put("paymentLinkId", created.id());
                values.put("paymentLinkUrl", created.approvalUrl());
                values.put("paymentAmountCentavos", amountCentavos);
                values.put("paymentOrderIdReference", id);
                values.put("paymentRecordId", paymentRecordId);
                values.put("paypalOrderExpiresAt", java.util.Date.from(expiresAt));
                values.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
                tx.update(order, values);
                if (requestKey != null) {
                    Map<String, Object> completedLock = new HashMap<>();
                    completedLock.put("status", "COMPLETED");
                    completedLock.put("paypalOrderId", created.id());
                    completedLock.put("approvalUrl", created.approvalUrl());
                    completedLock.put("paymentLinkId", created.id());
                    completedLock.put("paymentLinkUrl", created.approvalUrl());
                    completedLock.put("completedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
                    tx.update(requestKey, completedLock);
                }
                if (previousRecordId != null && !previousRecordId.isBlank() && !previousRecordId.equals(paymentRecordId)) {
                    tx.update(db.collection(PAYMENTS).document(previousRecordId), Map.of(
                            "status", "EXPIRED", "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
                }
                Map<String, Object> paymentDoc = paymentRecord(resolvedShopId, id, total, "PAYPAL", "PENDING", actorUid, actorName, created.id());
                paymentDoc.put("paypalOrderId", created.id());
                paymentDoc.put("currency", "PHP");
                paymentDoc.put("amount", total.doubleValue());
                tx.create(payment, paymentDoc);
                return withPayPalOrder(mapOrder(current), created.id(), created.approvalUrl(), amountCentavos, id);
            });
            mirrorOrderStatus(updated);
            return new PayPalOrderResult(updated, created.id(), created.approvalUrl());
        } catch (RuntimeException exception) {
            releasePaymentRequestLock(requestKey);
            throw exception;
        }
    }

    private PendingPayPalCandidate acquireOrInspectPayPalOrder(
            Firestore db, DocumentReference shop, DocumentReference order, DocumentReference requestKey,
            PayPalCallerScope scope, String shopId, String customerUserId, String id, Instant now,
            boolean replaceExpiredPending) {
        return FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop));
            DocumentSnapshot current = FirestoreSupport.await(tx.get(order));
            DocumentSnapshot requestSnapshot = requestKey == null ? null : FirestoreSupport.await(tx.get(requestKey));
            requireActiveShop(shopSnapshot);
            verifyOrderAccess(current, scope, shopId, customerUserId);
            String currentStatus = paymentStatus(current);
            if (requestSnapshot != null && requestSnapshot.exists()) {
                String reqStatus = requestSnapshot.getString("status");
                if ("COMPLETED".equals(reqStatus)) {
                    String cachedId = firstNonBlank(requestSnapshot.getString("paypalOrderId"), requestSnapshot.getString("paymentLinkId"));
                    String cachedUrl = firstNonBlank(requestSnapshot.getString("approvalUrl"), requestSnapshot.getString("paymentLinkUrl"));
                    String currentPaypalId = firstNonBlank(current.getString("paypalOrderId"), current.getString("paymentLinkId"));
                    if ("PENDING".equals(currentStatus) && !cachedId.isBlank() && cachedId.equals(currentPaypalId) && !replaceExpiredPending) {
                        boolean expiredLocally = isPayPalOrderExpiredLocally(current.get("paypalOrderExpiresAt"), now);
                        return new PendingPayPalCandidate(mapOrder(current), cachedId, cachedUrl, expiredLocally);
                    }
                }
                if ("CREATING".equals(reqStatus) && !isLockExpired(requestSnapshot, now)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "This PayPal payment request is already being processed. Wait a moment and retry.");
                }
            }
            if (paymentMethodPreference(current) != null && !"ONLINE".equals(paymentMethodPreference(current)))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is configured for cash payment.");
            requirePaymentTiming(current);
            if ("PENDING".equals(currentStatus)) {
                if ("PAYMONGO".equalsIgnoreCase(resolvedPaymentMethod(current))) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "This order already has a pending payment. Cancel it before creating a new PayPal order.");
                }
                if (!replaceExpiredPending) {
                    String existingId = firstNonBlank(current.getString("paypalOrderId"), current.getString("paymentLinkId"));
                    String existingUrl = current.getString("paymentLinkUrl");
                    if (!existingId.isBlank() && existingUrl != null && !existingUrl.isBlank()) {
                        boolean expiredLocally = isPayPalOrderExpiredLocally(current.get("paypalOrderExpiresAt"), now);
                        return new PendingPayPalCandidate(mapOrder(current), existingId, existingUrl, expiredLocally);
                    }
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "This order already has a pending payment. Cancel it before creating a new PayPal order.");
                }
            } else if (!"UNPAID".equals(currentStatus)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "A PayPal order can be created only for an unpaid order.");
            }
            long cents = Money.toCentavos(orderPrice(current));
            if (cents < 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PayPal payments require a total of at least ₱1.00.");
            if (requestKey != null) {
                Map<String, Object> lockData = new HashMap<>();
                lockData.put("shopId", shopId);
                lockData.put("orderId", id);
                lockData.put("status", "CREATING");
                lockData.put("amountCentavos", cents);
                lockData.put("createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
                lockData.put("expiresAt", java.util.Date.from(now.plus(PAYMENT_LOCK_LEASE)));
                tx.set(requestKey, lockData);
            }
            return null;
        });
    }

    public OrderSummary capturePayPalOrder(FirebasePrincipal principal, String orderId, PayPalCaptureRequest request) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        return capturePayPalOrderForTarget(PayPalCallerScope.STAFF, shopId, null, requireId(orderId), request, false);
    }

    public OrderSummary captureCustomerPayPalOrder(FirebasePrincipal principal, String orderId, PayPalCaptureRequest request) {
        requireRole(principal, "CUSTOMER");
        String userId = requireUserId(principal);
        return capturePayPalOrderForTarget(PayPalCallerScope.CUSTOMER, null, userId, requireId(orderId), request, true);
    }

    public OrderSummary capturePublicPayPalOrder(String orderId, PayPalCaptureRequest request) {
        return capturePayPalOrderForTarget(PayPalCallerScope.PUBLIC, null, null, requireId(orderId), request, true);
    }

    public PaymentSyncResult syncShopPayPalPayment(FirebasePrincipal principal, String orderId) {
        requireRole(principal, "STAFF", "OWNER");
        String shopId = requireShop(principal.shopId());
        return syncPayPalPaymentForTarget(PayPalCallerScope.STAFF, shopId, null, requireId(orderId));
    }

    public PaymentSyncResult syncCustomerPayPalPayment(FirebasePrincipal principal, String orderId) {
        requireRole(principal, "CUSTOMER");
        String userId = requireUserId(principal);
        return syncPayPalPaymentForTarget(PayPalCallerScope.CUSTOMER, null, userId, requireId(orderId));
    }

    private PaymentSyncResult syncPayPalPaymentForTarget(
            PayPalCallerScope scope, String expectedShopId, String expectedCustomerUserId, String id) {
        Firestore db = firebase.firestore();
        DocumentReference order = db.collection(ORDERS).document(id);
        DocumentSnapshot before = FirestoreSupport.await(order.get());
        String resolvedShopId = verifyOrderAccessAndActiveShop(db, before, scope, expectedShopId, expectedCustomerUserId);
        DocumentReference shop = db.collection(SHOPS).document(resolvedShopId);
        String storedPaypalId = firstNonBlank(before.getString("paypalOrderId"), before.getString("paymentLinkId"));

        if (isPaid(before)) {
            return syncResult(before, null);
        }
        if (!"PENDING".equals(paymentStatus(before)) || storedPaypalId.isBlank()
                || "PAYMONGO".equalsIgnoreCase(resolvedPaymentMethod(before))) {
            return syncResult(before, null);
        }
        if (!claimPaymentSyncAttempt(db, order)) {
            return syncResult(before, null);
        }

        PayPalGateway.OrderSnapshot snapshot = gateway().getOrder(storedPaypalId);
        String paypalStatus = snapshot == null || snapshot.status() == null
                ? "" : snapshot.status().trim().toUpperCase(Locale.ROOT);
        if ("COMPLETED".equals(paypalStatus)) {
            if (!matchesPayPalSnapshot(before, storedPaypalId, snapshot)) {
                log.warn("PayPal sync for order {} ignored a completed payment that does not match the order total, currency, or reference.", id);
                return syncResult(before, paypalStatus);
            }
            OrderSummary paid = commitPayPalCapture(db, shop, order, scope, resolvedShopId, expectedCustomerUserId,
                    storedPaypalId, capturedOrderFromSnapshot(snapshot, storedPaypalId),
                    before.getString("paymentRecordId"), Instant.now());
            return syncResult(paid, paypalStatus);
        }
        if ("APPROVED".equals(paypalStatus)) {
            PayPalGateway.CapturedOrder captured;
            try {
                captured = gateway().captureOrder(storedPaypalId);
            } catch (PayPalGateway.AlreadyCapturedException alreadyCaptured) {
                PayPalGateway.OrderSnapshot after = gateway().getOrder(storedPaypalId);
                if (after == null || !"COMPLETED".equalsIgnoreCase(after.status())
                        || !matchesPayPalSnapshot(before, storedPaypalId, after)) {
                    log.warn("PayPal sync for order {} found a payment that was already captured but did not match the order.", id);
                    return syncResult(before, after == null ? paypalStatus : after.status());
                }
                captured = capturedOrderFromSnapshot(after, storedPaypalId);
                paypalStatus = "COMPLETED";
            }
            if (!matchesCapturedOrder(before, storedPaypalId, captured)) {
                log.warn("PayPal sync for order {} rejected a capture that does not match the order total, currency, or reference.", id);
                return syncResult(before, captured.status());
            }
            OrderSummary paid = commitPayPalCapture(db, shop, order, scope, resolvedShopId, expectedCustomerUserId,
                    storedPaypalId, captured, before.getString("paymentRecordId"), Instant.now());
            return syncResult(paid, "COMPLETED");
        }
        return syncResult(before, paypalStatus.isEmpty() ? null : paypalStatus);
    }

    private boolean claimPaymentSyncAttempt(Firestore db, DocumentReference order) {
        Instant now = Instant.now();
        return FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot current = FirestoreSupport.await(tx.get(order));
            Instant lastAttempt = instant(current.get("paymentSyncAttemptedAt"));
            if (lastAttempt != null && lastAttempt.plus(PAYMENT_SYNC_MIN_INTERVAL).isAfter(now)) return false;
            tx.update(order, Map.of("paymentSyncAttemptedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            return true;
        });
    }

    private static PaymentSyncResult syncResult(OrderSummary order, String paypalStatus) {
        String status = "PAID".equals(order.paymentStatus())
                ? "PAID" : ("PENDING".equals(order.paymentStatus()) ? "PENDING_ONLINE" : "UNPAID");
        return new PaymentSyncResult(order.id(), status, paypalStatus);
    }

    private static PaymentSyncResult syncResult(DocumentSnapshot order, String paypalStatus) {
        return syncResult(mapOrder(order), paypalStatus);
    }

    private OrderSummary capturePayPalOrderForTarget(
            PayPalCallerScope scope, String expectedShopId, String expectedCustomerUserId,
            String id, PayPalCaptureRequest request, boolean requireRequestedPaypalOrderId) {
        String requestedPaypalOrderId = request == null || request.paypalOrderId() == null || request.paypalOrderId().isBlank()
                ? null : request.paypalOrderId().trim();
        Firestore db = firebase.firestore();
        DocumentReference order = db.collection(ORDERS).document(id);
        DocumentSnapshot before = FirestoreSupport.await(order.get());
        String resolvedShopId = verifyOrderAccessAndActiveShop(db, before, scope, expectedShopId, expectedCustomerUserId);
        DocumentReference shop = db.collection(SHOPS).document(resolvedShopId);

        String storedPaypalId = firstNonBlank(before.getString("paypalOrderId"), before.getString("paymentLinkId"));
        if (isPaid(before)) {
            String method = resolvedPaymentMethod(before);
            if (("PAYPAL".equalsIgnoreCase(method) || "ONLINE".equalsIgnoreCase(method))
                    && (requestedPaypalOrderId == null || requestedPaypalOrderId.equals(storedPaypalId))) {
                return mapOrder(before);
            }
            if (scope == PayPalCallerScope.PUBLIC) {
                return mapOrder(before);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is already paid.");
        }
        if (!"PENDING".equals(paymentStatus(before))) {
            if (scope == PayPalCallerScope.PUBLIC) {
                return mapOrder(before);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This order has no pending PayPal payment.");
        }
        if (storedPaypalId.isBlank() || "PAYMONGO".equalsIgnoreCase(resolvedPaymentMethod(before))) {
            if (scope == PayPalCallerScope.PUBLIC) {
                return mapOrder(before);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This order has no PayPal order ID. Cancel the legacy pending link and start a new PayPal payment.");
        }
        if (requireRequestedPaypalOrderId && requestedPaypalOrderId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PayPal order token is required.");
        }
        if (requestedPaypalOrderId != null && !requestedPaypalOrderId.equals(storedPaypalId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The PayPal order ID does not belong to this order.");
        }

        PayPalGateway.CapturedOrder captured;
        try {
            captured = gateway().captureOrder(storedPaypalId);
        } catch (PayPalGateway.AlreadyCapturedException alreadyCaptured) {
            PayPalGateway.OrderSnapshot snapshot = gateway().getOrder(storedPaypalId);
            if (snapshot == null || !"COMPLETED".equalsIgnoreCase(snapshot.status())) {
                if (scope == PayPalCallerScope.PUBLIC) {
                    return mapOrder(before);
                }
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "PayPal already captured this payment. Refresh the order to see its status.");
            }
            captured = capturedOrderFromSnapshot(snapshot, storedPaypalId);
        }
        if (!matchesCapturedOrder(before, storedPaypalId, captured)) {
            if (scope == PayPalCallerScope.PUBLIC) {
                return mapOrder(before);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "PayPal has not completed a payment matching this order's currency and total amount.");
        }

        return commitPayPalCapture(db, shop, order, scope, resolvedShopId, expectedCustomerUserId,
                storedPaypalId, captured, before.getString("paymentRecordId"), Instant.now());
    }

    private OrderSummary commitPayPalCapture(Firestore db, DocumentReference shop, DocumentReference order,
            PayPalCallerScope scope, String resolvedShopId, String expectedCustomerUserId,
            String storedPaypalId, PayPalGateway.CapturedOrder captured, String paymentRecordId, Instant paidAt) {
        OrderSummary capturedOrder = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop));
            DocumentSnapshot current = FirestoreSupport.await(tx.get(order));
            requireActiveShop(shopSnapshot);
            verifyOrderAccess(current, scope, resolvedShopId, expectedCustomerUserId);
            String currentPaypalId = firstNonBlank(current.getString("paypalOrderId"), current.getString("paymentLinkId"));
            if (isPaid(current)) {
                String method = resolvedPaymentMethod(current);
                if (("PAYPAL".equalsIgnoreCase(method) || "ONLINE".equalsIgnoreCase(method))
                        && currentPaypalId.equals(storedPaypalId)) {
                    return mapOrder(current);
                }
                if (scope == PayPalCallerScope.PUBLIC) {
                    return mapOrder(current);
                }
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is already paid.");
            }
            if (!"PENDING".equals(paymentStatus(current)) || !storedPaypalId.equals(currentPaypalId)
                    || !matchesCapturedOrder(current, storedPaypalId, captured)) {
                if (scope == PayPalCallerScope.PUBLIC) {
                    return mapOrder(current);
                }
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The pending payment changed before capture. Refresh the order.");
            }
            Map<String, Object> update = new HashMap<>();
            update.put("paymentStatus", "PAID");
            update.put("paymentMethod", "PAYPAL");
            update.put("paidAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            update.put("paidByUid", "PAYPAL");
            update.put("paidByName", "PayPal Sandbox");
            if (captured.captureId() != null && !captured.captureId().isBlank()) {
                update.put("paypalCaptureId", captured.captureId());
            }
            update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(order, update);
            if (paymentRecordId != null) {
                Map<String, Object> paymentUpdate = new HashMap<>();
                paymentUpdate.put("status", "PAID");
                paymentUpdate.put("method", "PAYPAL");
                paymentUpdate.put("paypalOrderId", storedPaypalId);
                paymentUpdate.put("externalPaymentId", captured.captureId() == null ? storedPaypalId : captured.captureId());
                paymentUpdate.put("paidAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
                paymentUpdate.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
                tx.update(db.collection(PAYMENTS).document(paymentRecordId), paymentUpdate);
            }
            return withPayment(mapOrder(current), "PAID", "PAYPAL", paidAt, "PAYPAL", "PayPal Sandbox");
        });
        mirrorOrderStatus(capturedOrder);
        return capturedOrder;
    }

    private String verifyOrderAccessAndActiveShop(
            Firestore db, DocumentSnapshot order, PayPalCallerScope scope,
            String expectedShopId, String expectedCustomerUserId) {
        verifyOrderAccess(order, scope, expectedShopId, expectedCustomerUserId);
        String resolvedShopId = scope == PayPalCallerScope.STAFF ? expectedShopId : order.getString("shopId");
        if (resolvedShopId == null || resolvedShopId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
        }
        requireActiveShop(FirestoreSupport.await(db.collection(SHOPS).document(resolvedShopId).get()));
        return resolvedShopId;
    }

    private static void verifyOrderAccess(
            DocumentSnapshot order, PayPalCallerScope scope, String expectedShopId, String expectedCustomerUserId) {
        if (!order.exists() || isDeleted(order)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order was not found.");
        if (scope == PayPalCallerScope.STAFF) {
            requireOwned(order, expectedShopId);
        } else if (scope == PayPalCallerScope.CUSTOMER) {
            if (!expectedCustomerUserId.equals(order.getString("customerUserId"))) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order was not found.");
            }
        }
    }

    private static boolean isPayPalOrderExpiredLocally(Object rawExpiresAt, Instant now) {
        Instant expiresAt = instant(rawExpiresAt);
        return expiresAt != null && now.isAfter(expiresAt);
    }

    private static boolean isPayPalOrderInactive(String paypalStatus) {
        if (paypalStatus == null || paypalStatus.isBlank()) return false;
        String upper = paypalStatus.trim().toUpperCase(Locale.ROOT);
        return "VOIDED".equals(upper) || "EXPIRED".equals(upper) || "CANCELLED".equals(upper) || "DECLINED".equals(upper);
    }

    public OrderSummary cancelPaymentLink(FirebasePrincipal principal, String orderId) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId()); String id = requireId(orderId);
        Firestore db = firebase.firestore(); DocumentReference shop = db.collection(SHOPS).document(shopId);
        DocumentReference order = db.collection(ORDERS).document(id);
        DocumentSnapshot before = FirestoreSupport.await(order.get()); requireVisible(before, shopId);
        if (!"PENDING".equals(paymentStatus(before))) throw new ResponseStatusException(HttpStatus.CONFLICT, "This order has no pending online payment to cancel.");
        String linkId = firstNonBlank(before.getString("paypalOrderId"), before.getString("paymentLinkId"));
        String recordId = before.getString("paymentRecordId");
        OrderSummary cancelled = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop)); DocumentSnapshot current = FirestoreSupport.await(tx.get(order));
            requireActiveShop(shopSnapshot); requireVisible(current, shopId);
            String currentLinkId = firstNonBlank(current.getString("paypalOrderId"), current.getString("paymentLinkId"));
            if (!"PENDING".equals(paymentStatus(current)) || !java.util.Objects.equals(linkId, currentLinkId))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The pending online payment changed before cancellation. Refresh the order.");
            Map<String, Object> update = new HashMap<>(); update.put("paymentStatus", "UNPAID"); update.put("paymentMethod", null);
            clearOnlineLink(update); update.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()); tx.update(order, update);
            if (recordId != null) tx.update(db.collection(PAYMENTS).document(recordId), Map.of("status", "CANCELLED", "updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            return mapOrderAfterPaymentReset(current);
        });
        mirrorOrderStatus(cancelled);
        return cancelled;
    }

    public OrderSummary advance(FirebasePrincipal principal, String orderId, ExpectedStageRequest request) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        String id = requireId(orderId);
        LaundryStage expected = parseStage(request == null ? null : request.expectedStage());
        if (expected == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The expected stage is invalid.");
        String clientRequestId = validateClientRequestId(request.clientRequestId());
        Firestore db = firebase.firestore();
        DocumentReference shop = db.collection(SHOPS).document(shopId);
        DocumentReference order = db.collection(ORDERS).document(id);
        var requestCollection = order.collection("stageAdvanceRequests");
        DocumentReference requestKey = requestCollection == null ? null : requestCollection.document(clientRequestId);
        DocumentReference history = db.collection(HISTORY).document();
        String changedBy = userId(principal);
        String changedByName = displayName(principal);
        String notificationCorrelationId = UUID.randomUUID().toString();
        OrderSummary advanced = FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot shopSnapshot = FirestoreSupport.await(tx.get(shop));
            DocumentSnapshot current = FirestoreSupport.await(tx.get(order));
            DocumentSnapshot requestSnapshot = requestKey == null ? null : FirestoreSupport.await(tx.get(requestKey));
            requireActiveShop(shopSnapshot);
            requireVisible(current, shopId);
            if (requestSnapshot != null && requestSnapshot.exists()) {
                if (!expected.name().equals(requestSnapshot.getString("expectedStage")))
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "This client request UUID was already used for a different stage transition.");
                LaundryStage storedResult = parseStage(requestSnapshot.getString("resultStage"));
                if (storedResult == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "The prior stage request needs reconciliation.");
                return replaceStage(mapOrder(current), storedResult);
            }
            LaundryStage stage = parseStage(current.getString("stage"));
            if (stage == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "The order has an invalid stage and cannot be advanced.");
            if (stage != expected) throw new ResponseStatusException(HttpStatus.CONFLICT, "The order stage changed. Refresh before advancing it.");
            if (stage == LaundryStage.CLAIMED) throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is already at the final stage, Claimed.");
            LaundryStage next = stage.next();
            if (next == LaundryStage.CLAIMED && !isPaid(current)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Order must be paid before it can be claimed");
            }
            Map<String, Object> stageUpdate = new HashMap<>();
            stageUpdate.put("stage", next.name());
            stageUpdate.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            if (next == LaundryStage.READY) stageUpdate.put("readyAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            tx.update(order, stageUpdate);
            tx.create(history, historyValues(shopId, id, next, changedBy, changedByName));
            if (requestKey != null) tx.create(requestKey, Map.of("shopId", shopId, "orderId", id, "expectedStage", expected.name(),
                    "resultStage", next.name(), "createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            if (next == LaundryStage.READY && current.getString("customerUserId") != null
                    && !current.getString("customerUserId").isBlank()) {
                DocumentReference notification = db.collection("notificationOutbox").document(id + "_READY");
                Map<String, Object> event = new HashMap<>();
                event.put("eventId", id + "_READY"); event.put("eventType", "READY");
                event.put("correlationId", notificationCorrelationId);
                event.put("shopId", shopId); event.put("orderId", id);
                event.put("customerUserId", current.getString("customerUserId"));
                event.put("status", "PENDING"); event.put("attempts", 0);
                event.put("nextAttemptAtMillis", System.currentTimeMillis());
                event.put("createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
                tx.create(notification, event);
            }
            return replaceStage(mapOrder(current), next);
        });
        mirrorOrderStatus(advanced);
        return advanced;
    }

    /** Compatibility entry point for older in-process callers; HTTP callers must provide expectedStage. */
    public OrderSummary advance(FirebasePrincipal principal, String orderId) {
        requireRole(principal, "STAFF");
        String shopId = requireShop(principal.shopId());
        DocumentSnapshot current = FirestoreSupport.await(firebase.firestore().collection(ORDERS).document(requireId(orderId)).get());
        requireVisible(current, shopId);
        LaundryStage currentStage = parseStage(current.getString("stage"));
        if (currentStage == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "The order has an invalid stage and cannot be advanced.");
        return advance(principal, orderId, new ExpectedStageRequest(currentStage.name(), UUID.randomUUID().toString()));
    }

    private static void requireActiveService(DocumentSnapshot service, String shopId) {
        if (!service.exists() || !shopId.equals(service.getString("shopId"))) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The selected service was not found in this shop.");
        if (!Boolean.TRUE.equals(service.getBoolean("active"))) throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service is no longer active. Refresh the service list and try again.");
    }

    private static void validateAddOnSelections(List<AddOnSelection> selections) {
        if (selections == null || selections.size() > 20)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An order can contain at most 20 add-on rows.");
        for (AddOnSelection selection : selections) {
            if (selection == null || selection.addOnId() == null || selection.addOnId().isBlank()
                    || selection.addOnId().contains("/") || selection.quantity() == null
                    || selection.quantity() < 1 || selection.quantity() > 999)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Each add-on needs a valid ID and quantity from 1 to 999.");
        }
    }

    private static void requireActiveAddOn(DocumentSnapshot addOn, String shopId) {
        if (!addOn.exists() || !shopId.equals(addOn.getString("shopId")))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The selected add-on was not found in this shop.");
        if (!Boolean.TRUE.equals(addOn.getBoolean("active")))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected add-on is no longer active. Refresh the add-on list and try again.");
    }

    private static BigDecimal requireCatalogPrice(Object raw, String label) {
        BigDecimal price = OrderPricing.decimal(raw);
        if (price == null || price.compareTo(BigDecimal.ZERO) < 0 || price.compareTo(MAX_PRICE) > 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected " + label.toLowerCase(Locale.ROOT) + " has an invalid catalog price.");
        return OrderPricing.money(price);
    }

    private static BigDecimal validateActualWeight(BigDecimal value) {
        if (value == null) return null;
        if (value.compareTo(BigDecimal.ZERO) <= 0 || value.compareTo(MAX_KILOS) > 0 || value.scale() > 2)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Actual weight must be greater than 0 and no more than 999.99 kg, with at most 2 decimal places.");
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    public static Invoice invoice(DocumentSnapshot order, DocumentSnapshot shop) {
        Map<?, ?> service = order.get("service") instanceof Map<?, ?> values ? values : Map.of();
        String billingType = first(string(service.get("billingType")), OrderPricing.billingType(null, orderUnit(order)));
        BigDecimal quantity = orderQuantity(order);
        BigDecimal addOnsSubtotal = nullableDecimal(order.get("addOnsSubtotal"));
        if (addOnsSubtotal == null) addOnsSubtotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        Object rawAddOns = order.get("addOns");
        List<OrderAddOnLine> addOns = new ArrayList<>();
        if (rawAddOns instanceof List<?> values) for (Object raw : values) {
            if (!(raw instanceof Map<?, ?> line)) continue;
            String id = string(line.get("id"));
            String name = string(line.get("name"));
            String unit = string(line.get("unit"));
            BigDecimal unitPrice = nullableDecimal(line.get("unitPrice"));
            BigDecimal lineTotal = nullableDecimal(line.get("lineTotal"));
            Object lineQuantity = line.get("quantity");
            int count = lineQuantity instanceof Number number ? number.intValue() : 0;
            addOns.add(new OrderAddOnLine(id, name, unit, unitPrice, count, lineTotal));
        }
        BigDecimal total = orderPrice(order);
        BigDecimal serviceSubtotal = nullableDecimal(order.get("serviceSubtotal"));
        if (serviceSubtotal == null) serviceSubtotal = total.subtract(addOnsSubtotal).setScale(2, RoundingMode.HALF_UP);
        ServiceSnapshot serviceSnapshot = new ServiceSnapshot(
                first(string(service.get("id")), order.getString("serviceId")),
                first(string(service.get("name")), order.getString("serviceName")),
                first(string(service.get("category")), "Other"), billingType,
                nullableDecimal(service.get("unitPrice")), nullableDecimal(service.get("capacityKg")),
                nullableDecimal(service.get("minimumKg")), first(string(service.get("notes")), ""));
        BigDecimal billedWeightKg = nullableDecimal(order.get("billedWeightKg"));
        if (billedWeightKg == null && "PER_KG".equals(billingType)
                && serviceSnapshot.minimumKg() != null && quantity.compareTo(serviceSnapshot.minimumKg()) < 0)
            billedWeightKg = serviceSnapshot.minimumKg();
        String paymentMethod = resolvedPaymentMethod(order);
        if (paymentMethod == null) paymentMethod = paymentMethodPreference(order);
        return new Invoice(first(shop == null ? null : shop.getString("name"), "Laundry shop"), first(shop == null ? null : shop.getString("contactNumber"), ""),
                order.getString("orderCode"), instant(order.get("createdAt")), order.getString("customerName"),
                serviceSnapshot, quantity, first(order.getString("quantityUnit"), orderUnit(order)),
                nullableDecimal(order.get("actualWeightKg")), billedWeightKg, List.copyOf(addOns), serviceSubtotal, addOnsSubtotal,
                total, paymentMethod, paymentTiming(order), paymentStatus(order), instant(order.get("paidAt")));
    }

    private static String string(Object value) { return value instanceof String text ? text : null; }
    private static String first(String value, String fallback) {
        return value == null || value.isBlank() ? fallback == null ? "" : fallback : value;
    }

    private static Map<String, Object> historyValues(String shopId, String orderId, LaundryStage stage, String changedBy, String changedByName) {
        Map<String, Object> values = new HashMap<>();
        values.put("shopId", shopId); values.put("orderId", orderId); values.put("stage", stage.name());
        values.put("changedBy", changedBy); values.put("changedByName", changedByName);
        values.put("changedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        return values;
    }

    private static Map<String, Object> priceHistoryValues(BigDecimal previousPrice, BigDecimal newPrice, String uid, String name) {
        Map<String, Object> values = new HashMap<>();
        values.put("previousPrice", previousPrice == null ? null : Money.toCentavos(previousPrice));
        values.put("newPrice", Money.toCentavos(newPrice)); values.put("priceUnit", "CENTAVOS");
        values.put("changedByUid", uid); values.put("changedByName", name);
        values.put("changedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        return values;
    }

    private static Map<String, Object> paymentRecord(String shopId, String orderId, BigDecimal amount, String method,
            String status, String actorUid, String actorName, String linkId) {
        Map<String, Object> values = new HashMap<>();
        values.put("shopId", shopId); values.put("orderId", orderId); values.put("amountCentavos", Money.toCentavos(amount));
        values.put("method", method); values.put("status", status); values.put("createdByUid", actorUid);
        values.put("createdByName", actorName); values.put("paymentLinkId", linkId);
        values.put("createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        values.put("updatedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        if ("PAID".equals(status)) values.put("paidAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        return values;
    }
    private static void clearOnlineLink(Map<String, Object> values) {
        values.put("paypalOrderId", com.google.cloud.firestore.FieldValue.delete());
        values.put("paymentLinkId", com.google.cloud.firestore.FieldValue.delete());
        values.put("paymentLinkUrl", com.google.cloud.firestore.FieldValue.delete());
        values.put("paymentAmountCentavos", com.google.cloud.firestore.FieldValue.delete());
        values.put("paymentOrderIdReference", com.google.cloud.firestore.FieldValue.delete());
        values.put("paymentRecordId", com.google.cloud.firestore.FieldValue.delete());
        values.put("paypalOrderExpiresAt", com.google.cloud.firestore.FieldValue.delete());
    }

    private static CustomerOrderSummary customerSummary(Firestore db, DocumentSnapshot order) {
        String shopId = order.getString("shopId");
        String shopName = "Laundry shop";
        String shopImageUrl = null;
        if (shopId != null && !shopId.isBlank()) {
            DocumentSnapshot shop = FirestoreSupport.await(db.collection(SHOPS).document(shopId).get());
            if (shop.exists() && shop.getString("name") != null && !shop.getString("name").isBlank()) shopName = shop.getString("name");
            if (shop.exists()) shopImageUrl = OwnerShopService.profileImageUrl(shop);
        }
        String status = paymentStatus(order);
        String method = resolvedPaymentMethod(order);
        String paypalOrderId = null;
        String paymentLinkUrl = null;
        if ("PENDING".equals(status) && !"PAYMONGO".equalsIgnoreCase(method)) {
            String rawId = firstNonBlank(order.getString("paypalOrderId"), order.getString("paymentLinkId"));
            String rawUrl = order.getString("paymentLinkUrl");
            if (!rawId.isBlank()) paypalOrderId = rawId;
            if (rawUrl != null && !rawUrl.isBlank()) paymentLinkUrl = rawUrl;
        }
        return new CustomerOrderSummary(order.getId(), order.getString("orderCode"), shopName,
                order.getString("serviceName"), orderQuantity(order), orderPrice(order),
                parseStage(order.getString("stage")), status, method,
                instant(order.get("paidAt")), instant(order.get("createdAt")), orderUnit(order),
                orderBillingType(order), nullableDecimal(order.get("actualWeightKg")),
                paymentMethodPreference(order), paymentTiming(order), paypalOrderId, paymentLinkUrl, shopImageUrl);
    }

    private static OrderSummary mapOrder(DocumentSnapshot snapshot) {
        String name = snapshot.getString("customerName");
        String linkId = first(snapshot.getString("paypalOrderId"), snapshot.getString("paymentLinkId"));
        if (linkId.isBlank()) linkId = null;
        return new OrderSummary(snapshot.getId(), snapshot.getString("shopId"), snapshot.getString("orderCode"),
                name == null ? "" : name, snapshot.getString("mobile"), snapshot.getString("customerUserId"),
                snapshot.getString("serviceId"), snapshot.getString("serviceName"), orderQuantity(snapshot),
                orderPrice(snapshot), snapshot.getString("notes"), parseStage(snapshot.getString("stage")),
                instant(snapshot.get("createdAt")), snapshot.getString("createdBy"), paymentStatus(snapshot),
                resolvedPaymentMethod(snapshot), instant(snapshot.get("paidAt")), snapshot.getString("paidByUid"),
                snapshot.getString("paidByName"), linkId, snapshot.getString("paymentLinkUrl"),
                snapshot.getLong("paymentAmountCentavos"), snapshot.getString("paymentOrderIdReference"), orderUnit(snapshot),
                paymentMethodPreference(snapshot), paymentTiming(snapshot),
                orderBillingType(snapshot), nullableDecimal(snapshot.get("actualWeightKg")));
    }

    private static StageHistory mapHistory(DocumentSnapshot snapshot) {
        return new StageHistory(snapshot.getId(), parseStage(snapshot.getString("stage")), snapshot.getString("changedBy"),
                snapshot.getString("changedByName"), instant(snapshot.get("changedAt")));
    }
    private static PriceHistory mapPriceHistory(DocumentSnapshot snapshot) {
        String unit = snapshot.getString("priceUnit");
        return new PriceHistory(snapshot.getId(), Money.fromPriceLog(unit, snapshot.get("previousPrice")),
                Money.fromPriceLog(unit, snapshot.get("newPrice")),
                snapshot.getString("changedByUid"), snapshot.getString("changedByName"), instant(snapshot.get("changedAt")));
    }
    private static OrderAuditEntry mapAudit(DocumentSnapshot snapshot) {
        List<OrderAuditChange> changes = new ArrayList<>();
        Object raw = snapshot.get("changes");
        if (raw instanceof List<?> rows) for (Object item : rows) {
            if (!(item instanceof Map<?, ?> row)) continue;
            changes.add(new OrderAuditChange(string(row.get("field")), string(row.get("previousValue")),
                    string(row.get("newValue"))));
        }
        return new OrderAuditEntry(snapshot.getId(), snapshot.getString("action"), snapshot.getString("changedByUid"),
                snapshot.getString("changedByName"), instant(snapshot.get("changedAt")), snapshot.getString("reason"),
                List.copyOf(changes));
    }
    private static Map<String, Object> auditValues(String action, String uid, String name, String reason,
            List<OrderAuditChange> changes) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (OrderAuditChange change : changes) {
            Map<String, Object> row = new HashMap<>();
            row.put("field", change.field()); row.put("previousValue", change.previousValue()); row.put("newValue", change.newValue());
            rows.add(row);
        }
        Map<String, Object> values = new HashMap<>();
        values.put("action", action); values.put("changedByUid", uid); values.put("changedByName", name);
        values.put("changedAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
        values.put("reason", reason == null ? "" : reason); values.put("changes", rows);
        return values;
    }
    private static List<OrderAuditChange> auditChanges(OrderSummary previous, String customerName, String mobile,
            String serviceId, String serviceName, String unit, BigDecimal quantity, BigDecimal actualWeightKg,
            String previousAddOns, String newAddOns, String notes, BigDecimal total) {
        List<OrderAuditChange> changes = new ArrayList<>();
        addAuditChange(changes, "customerName", previous.customerName(), customerName);
        addAuditChange(changes, "mobile", previous.mobile(), mobile);
        addAuditChange(changes, "service", previous.serviceId() + " (" + previous.serviceName() + ")",
                serviceId + " (" + serviceName + ")");
        addAuditChange(changes, "quantity", plain(previous.kilos()), plain(quantity));
        addAuditChange(changes, "unit", previous.unit(), unit);
        addAuditChange(changes, "actualWeightKg", plain(previous.actualWeightKg()), plain(actualWeightKg));
        addAuditChange(changes, "addOns", previousAddOns, newAddOns);
        addAuditChange(changes, "notes", previous.notes(), notes);
        addAuditChange(changes, "totalPrice", plain(previous.totalPrice()), plain(total));
        return List.copyOf(changes);
    }
    private static void addAuditChange(List<OrderAuditChange> changes, String field, String previousValue, String newValue) {
        String before = previousValue == null ? "" : previousValue;
        String after = newValue == null ? "" : newValue;
        if (!before.equals(after)) changes.add(new OrderAuditChange(field, before, after));
    }
    private static String plain(BigDecimal value) { return value == null ? "" : value.toPlainString(); }
    private static Map<String, Integer> addOnCounts(Object raw) {
        Map<String, Integer> counts = new HashMap<>();
        if (raw instanceof List<?> rows) for (Object item : rows) {
            if (!(item instanceof Map<?, ?> row)) continue;
            String id = string(row.get("id"));
            Object rawQuantity = row.get("quantity");
            int quantity = rawQuantity instanceof Number number ? number.intValue() : 0;
            if (id != null && !id.isBlank() && quantity > 0) counts.merge(id, quantity, Integer::sum);
        }
        return counts;
    }
    private static String addOnSummary(Object raw) {
        if (!(raw instanceof List<?> rows)) return "";
        StringBuilder summary = new StringBuilder();
        for (Object item : rows) {
            if (!(item instanceof Map<?, ?> row)) continue;
            String name = firstNonBlank(string(row.get("name")), string(row.get("id")));
            Object rawQuantity = row.get("quantity");
            int quantity = rawQuantity instanceof Number number ? number.intValue() : 0;
            if (name.isBlank() || quantity <= 0) continue;
            if (summary.length() > 0) summary.append(", ");
            summary.append(name).append(" x").append(quantity);
        }
        return summary.toString();
    }
    private static OrderSummary replaceStage(OrderSummary order, LaundryStage stage) {
        return new OrderSummary(order.id(), order.shopId(), order.orderCode(), order.customerName(), order.mobile(), order.customerUserId(),
                order.serviceId(), order.serviceName(), order.kilos(), order.totalPrice(), order.notes(), stage, order.createdAt(), order.createdBy(),
                order.paymentStatus(), order.paymentMethod(), order.paidAt(), order.paidByUid(), order.paidByName(), order.paymentLinkId(),
                order.paymentLinkUrl(), order.paymentAmountCentavos(), order.paymentOrderIdReference(), order.unit(),
                order.paymentMethodPreference(), order.paymentTiming(), order.billingType(), order.actualWeightKg());
    }

    private void mirrorOrderStatus(OrderSummary order) {
        if (orderStatusStore == null || order == null || order.stage() == null) return;
        try {
            orderStatusStore.publish(order.id(), order.shopId(), order.customerUserId(),
                    customerUid(order.customerUserId()), order.stage().name(), order.paymentStatus());
        } catch (RuntimeException exception) {
            log.warn("Live status mirror failed for order {}; the order change was kept.", order.id(), exception);
        }
    }

    private void ensureOrderStatus(OrderSummary order) {
        if (orderStatusStore == null || order == null || order.stage() == null) return;
        try {
            orderStatusStore.ensure(order.id(), order.shopId(), order.customerUserId(),
                    customerUid(order.customerUserId()), order.stage().name(), order.paymentStatus());
        } catch (RuntimeException exception) {
            log.warn("Lazy live status creation failed for order {}; the API status still applies.", order.id(), exception);
        }
    }

    private void ensureOrderStatus(String orderId, String shopId, String customerId, String stage, String status) {
        if (orderStatusStore == null || stage == null || parseStage(stage) == null) return;
        try {
            orderStatusStore.ensure(orderId, shopId, customerId, customerUid(customerId), stage, status);
        } catch (RuntimeException exception) {
            log.warn("Lazy live status creation failed for order {}; the API status still applies.", orderId, exception);
        }
    }

    private String customerUid(String customerUserId) {
        if (customerUserId == null || customerUserId.isBlank() || userAccounts == null) return null;
        try {
            java.util.Optional<UserAccount> account = userAccounts.findById(customerUserId);
            return account == null ? null : account.map(UserAccount::firebaseUid).orElse(null);
        } catch (RuntimeException exception) {
            log.warn("Could not resolve the Firebase uid for customer {}; the live status node omits customerUid.",
                    customerUserId);
            return null;
        }
    }
    private static OrderSummary replacePrice(OrderSummary order, BigDecimal price) {
        return new OrderSummary(order.id(), order.shopId(), order.orderCode(), order.customerName(), order.mobile(), order.customerUserId(),
                order.serviceId(), order.serviceName(), order.kilos(), price, order.notes(), order.stage(), order.createdAt(), order.createdBy(),
                order.paymentStatus(), order.paymentMethod(), order.paidAt(), order.paidByUid(), order.paidByName(), order.paymentLinkId(),
                order.paymentLinkUrl(), order.paymentAmountCentavos(), order.paymentOrderIdReference(), order.unit(),
                order.paymentMethodPreference(), order.paymentTiming(), order.billingType(), order.actualWeightKg());
    }
    private static OrderSummary withPayment(OrderSummary order, String status, String method, Instant paidAt, String uid, String name) {
        return new OrderSummary(order.id(), order.shopId(), order.orderCode(), order.customerName(), order.mobile(), order.customerUserId(),
                order.serviceId(), order.serviceName(), order.kilos(), order.totalPrice(), order.notes(), order.stage(), order.createdAt(),
                order.createdBy(), status, method, paidAt, uid, name, order.paymentLinkId(), order.paymentLinkUrl(),
                order.paymentAmountCentavos(), order.paymentOrderIdReference(), order.unit(), order.paymentMethodPreference(), order.paymentTiming(),
                order.billingType(), order.actualWeightKg());
    }
    private static OrderSummary withPayPalOrder(OrderSummary order, String paypalOrderId, String approvalUrl, long amount, String orderReference) {
        return new OrderSummary(order.id(), order.shopId(), order.orderCode(), order.customerName(), order.mobile(), order.customerUserId(),
                order.serviceId(), order.serviceName(), order.kilos(), order.totalPrice(), order.notes(), order.stage(), order.createdAt(),
                order.createdBy(), "PENDING", "PAYPAL", order.paidAt(), order.paidByUid(), order.paidByName(), paypalOrderId, approvalUrl, amount,
                orderReference, order.unit(), order.paymentMethodPreference(), order.paymentTiming(), order.billingType(), order.actualWeightKg());
    }
    private static OrderSummary mapOrderAfterPaymentReset(DocumentSnapshot current) {
        OrderSummary order = mapOrder(current);
        return new OrderSummary(order.id(), order.shopId(), order.orderCode(), order.customerName(), order.mobile(), order.customerUserId(),
                order.serviceId(), order.serviceName(), order.kilos(), order.totalPrice(), order.notes(), order.stage(), order.createdAt(),
                order.createdBy(), "UNPAID", null, null, null, null, null, null, null, null, order.unit(),
                order.paymentMethodPreference(), order.paymentTiming(), order.billingType(), order.actualWeightKg());
    }
    private static PayPalGateway.CapturedOrder capturedOrderFromSnapshot(
            PayPalGateway.OrderSnapshot snapshot, String fallbackPaypalOrderId) {
        String id = snapshot.id() == null || snapshot.id().isBlank() ? fallbackPaypalOrderId : snapshot.id();
        return new PayPalGateway.CapturedOrder(id, "COMPLETED", snapshot.amount(), snapshot.currency(), snapshot.captureId());
    }

    private static boolean matchesPayPalSnapshot(DocumentSnapshot order, String expectedPaypalOrderId,
            PayPalGateway.OrderSnapshot snapshot) {
        if (snapshot == null) return false;
        if (snapshot.id() != null && !snapshot.id().isBlank() && !expectedPaypalOrderId.equals(snapshot.id())) return false;
        String reference = snapshot.reference();
        if (reference != null && !reference.isBlank()) {
            String expectedReference = firstNonBlank(order.getString("paymentOrderIdReference"), order.getId());
            if (!reference.equals(expectedReference) && !reference.equals(order.getId())) return false;
        }
        if (snapshot.currency() == null || !"PHP".equalsIgnoreCase(snapshot.currency())) return false;
        if (snapshot.amount() == null) return false;
        long orderTotal = Money.toCentavos(orderPrice(order));
        Long storedCentavos = order.getLong("paymentAmountCentavos");
        long snapshotCentavos = Money.toCentavos(snapshot.amount());
        return snapshotCentavos == orderTotal && (storedCentavos == null || storedCentavos.longValue() == snapshotCentavos);
    }

    private static boolean matchesCapturedOrder(DocumentSnapshot order, String expectedPaypalOrderId,
            PayPalGateway.CapturedOrder captured) {
        if (captured == null || !"PENDING".equals(paymentStatus(order))) return false;
        if (!"COMPLETED".equalsIgnoreCase(captured.status())) return false;
        if (!"PHP".equalsIgnoreCase(captured.currency())) return false;
        if (captured.id() != null && !captured.id().isBlank() && !expectedPaypalOrderId.equals(captured.id())) return false;
        if (captured.amount() == null) return false;
        long orderTotal = Money.toCentavos(orderPrice(order));
        Long storedCentavos = order.getLong("paymentAmountCentavos");
        long capturedCentavos = Money.toCentavos(captured.amount());
        return capturedCentavos == orderTotal && (storedCentavos == null || storedCentavos.longValue() == capturedCentavos);
    }
    private static boolean isLockExpired(DocumentSnapshot lockDoc, Instant now) {
        Instant expiresAt = instant(lockDoc.get("expiresAt"));
        if (expiresAt != null) return now.isAfter(expiresAt);
        Instant createdAt = instant(lockDoc.get("createdAt"));
        if (createdAt != null) return now.isAfter(createdAt.plus(PAYMENT_LOCK_LEASE));
        return true;
    }
    private static void releasePaymentRequestLock(DocumentReference requestKey) {
        if (requestKey == null) return;
        try {
            FirestoreSupport.await(requestKey.delete());
        } catch (RuntimeException ignored) { }
    }
    private static String resolvedPaymentMethod(DocumentSnapshot order) {
        String method = order.getString("paymentMethod");
        if (method == null || method.isBlank()) return null;
        if ("PAYMONGO".equalsIgnoreCase(method)) return "PAYMONGO";
        if ("PAYPAL".equalsIgnoreCase(method)) return "PAYPAL";
        if ("ONLINE".equalsIgnoreCase(method) && ("PAYMONGO".equalsIgnoreCase(order.getString("paidByUid"))
                || (order.getString("paypalOrderId") == null && order.getString("paymentLinkId") != null))) {
            return "PAYMONGO";
        }
        return method;
    }
    private static String resolvedPaymentEventMethod(DocumentSnapshot row) {
        String method = row.getString("method");
        if (method == null || method.isBlank()) return null;
        if ("ONLINE".equalsIgnoreCase(method) && row.getString("paypalOrderId") == null && row.getString("paymentLinkId") != null) {
            return "PAYMONGO";
        }
        return method;
    }
    private PayPalGateway gateway() {
        if (payPal == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "PayPal Sandbox is not configured in this service instance.");
        return payPal;
    }
    private static boolean isPaid(DocumentSnapshot order) { return "PAID".equals(order.getString("paymentStatus")); }
    private static boolean isPaymentLocked(DocumentSnapshot order) { return "PAID".equals(paymentStatus(order)) || "PENDING".equals(paymentStatus(order)); }
    private static BigDecimal orderQuantity(DocumentSnapshot order) {
        Object quantityField = order.get("quantity");
        Object kilosField = order.get("kilos");
        Object raw = quantityField != null ? quantityField : kilosField;
        return raw == null ? null : nullableDecimal(raw);
    }
    private static String orderUnit(DocumentSnapshot order) {
        String unit = first(order.getString("quantityUnit"), order.getString("unit"));
        return unit.isBlank() ? "kg" : unit;
    }
    private static String orderBillingType(DocumentSnapshot order) {
        Map<?, ?> service = order.get("service") instanceof Map<?, ?> values ? values : Map.of();
        String configured = string(service.get("billingType"));
        if (configured != null && !configured.isBlank()) return OrderPricing.billingType(configured, null);
        String unit = first(order.getString("quantityUnit"), order.getString("unit"));
        if (!unit.isBlank()) return OrderPricing.billingType(null, unit);
        return order.get("kilos") != null || order.get("quantity") != null ? "PER_KG" : null;
    }
    private static String serviceUnit(DocumentSnapshot service) {
        String unit = service.getString("unit");
        if (unit == null || !List.of("kg", "piece", "load").contains(unit))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected service has an invalid unit. Update the service before creating an order.");
        return unit;
    }
    private static BigDecimal orderPrice(DocumentSnapshot order) {
        return Money.fromFirestore(order.get("totalPriceCentavos"), order.get("totalPrice"));
    }
    private static boolean isPaidOnlineForStoredLink(DocumentSnapshot order) {
        return "PAID".equals(paymentStatus(order)) && "ONLINE".equals(order.getString("paymentMethod"))
                && order.getString("paymentLinkId") != null && !order.getString("paymentLinkId").isBlank();
    }
    private static String paymentStatus(DocumentSnapshot order) {
        String status = order.getString("paymentStatus");
        return "PAID".equals(status) || "PENDING".equals(status) ? status : "UNPAID";
    }
    private static String paymentMethodPreference(DocumentSnapshot order) {
        String preference = order.getString("paymentMethodPreference");
        return "ONLINE".equals(preference) || "CASH".equals(preference) ? preference : null;
    }
    private static String paymentTiming(DocumentSnapshot order) {
        String timing = order.getString("paymentTiming");
        return timing == null || timing.isBlank() || "PAY_NOW".equals(timing) ? "PAY_NOW" : "PAY_AT_CLAIM";
    }
    private static void requirePaymentTiming(DocumentSnapshot order) {
        LaundryStage stage = parseStage(order.getString("stage"));
        if (stage == null || stage == LaundryStage.CLAIMED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment cannot be recorded at this order stage.");
        if ("PAY_AT_CLAIM".equals(paymentTiming(order)) && stage != LaundryStage.READY)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is set to be paid at claim. Record payment when it is Ready for pickup.");
    }
    private static String validatePaymentMethodPreference(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if ("PAYPAL".equals(normalized)) return "ONLINE";
        if (!List.of("CASH", "ONLINE").contains(normalized))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment method must be CASH or ONLINE.");
        return normalized;
    }
    private static String validatePaymentTiming(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!List.of("PAY_NOW", "PAY_AT_CLAIM").contains(normalized))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment timing must be PAY_NOW or PAY_AT_CLAIM.");
        return normalized;
    }
    private static String validateClientRequestId(String value) {
        if (value == null || !value.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid client request UUID is required.");
        return UUID.fromString(value).toString();
    }
    private static String orderRequestFingerprint(String... fields) {
        StringBuilder canonical = new StringBuilder();
        for (String field : fields) {
            String value = field == null ? "" : field;
            canonical.append(value.length()).append(':').append(value).append('|');
        }
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
    private static BigDecimal validateKilos(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0 || value.compareTo(MAX_KILOS) > 0 || value.scale() > 2)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kilos must be greater than 0 and no more than 999.99, with at most 2 decimal places.");
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }
    private static BigDecimal validatePrice(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(MAX_PRICE) > 0 || value.scale() > 2)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Total price must be from 0.00 to 999999.99, with at most 2 decimal places.");
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }
    private static BigDecimal decimal(Object value) {
        BigDecimal parsed = nullableDecimal(value);
        return parsed == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : parsed;
    }
    private static BigDecimal nullableDecimal(Object value) {
        if (value == null) return null;
        if (value instanceof BigDecimal decimal) return decimal.setScale(2, RoundingMode.HALF_UP);
        if (value instanceof Number number) return BigDecimal.valueOf(number.doubleValue()).setScale(2, RoundingMode.HALF_UP);
        if (value instanceof String text && !text.isBlank()) {
            try { return new BigDecimal(text.trim()).setScale(2, RoundingMode.HALF_UP); }
            catch (NumberFormatException ignored) { return null; }
        }
        return null;
    }
    private static Instant instant(Object value) {
        java.time.LocalDateTime dateTime = FirestoreSupport.dateTime(value);
        return dateTime == null ? null : dateTime.toInstant(java.time.ZoneOffset.UTC);
    }
    private static LaundryStage parseStage(String value) {
        if (value == null || value.isBlank()) return null;
        try { return LaundryStage.valueOf(value.trim().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown laundry stage."); }
    }
    private static void requireOwned(DocumentSnapshot order, String shopId) {
        if (!order.exists() || !shopId.equals(order.getString("shopId"))) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order was not found in this shop.");
    }
    private static boolean isDeleted(DocumentSnapshot order) {
        return order != null && order.get("deletedAt") != null;
    }
    private static void requireVisible(DocumentSnapshot order, String shopId) {
        requireOwned(order, shopId);
        if (isDeleted(order)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order was not found in this shop.");
    }
    private static void requireOrderMutable(DocumentSnapshot order) {
        if (LaundryStage.CLAIMED.name().equals(order.getString("stage")))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Claimed orders cannot be edited or deleted.");
        String status = paymentStatus(order);
        if ("PENDING".equals(status))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This order has a PayPal payment in progress. Cancel the payment link before changing or deleting the order.");
        if ("PAID".equals(status))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Paid orders cannot be edited or deleted.");
    }
    private void removeOrderStatus(String orderId) {
        if (orderStatusStore == null) return;
        try {
            orderStatusStore.remove(orderId);
        } catch (RuntimeException exception) {
            log.warn("Could not remove the live status node for order {}; the order was still deleted.", orderId, exception);
        }
    }
    private static void requireActiveShop(DocumentSnapshot shop) {
        if (!shop.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
        if (!"ACTIVE".equals(shop.getString("status"))) throw new ResponseStatusException(HttpStatus.FORBIDDEN, ShopOperationPolicy.blockedMessage(shop.getString("status")));
    }
    private static void requireRole(FirebasePrincipal principal, String... allowed) {
        if (principal == null || java.util.Arrays.stream(allowed).noneMatch(role -> role.equals(principal.role()))) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to access shop orders.");
    }
    private static String requireShop(String shopId) {
        if (shopId == null || shopId.isBlank()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not linked to a shop.");
        return shopId;
    }
    private static String requireUserId(FirebasePrincipal principal) {
        if (principal.userId() == null || principal.userId().isBlank())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not linked to a customer profile.");
        return principal.userId();
    }
    private static String requireId(String id) {
        if (id == null || id.isBlank() || id.contains("/")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid order or service ID.");
        return id;
    }
    private static String userId(FirebasePrincipal principal) { return principal.userId() == null ? principal.uid() : principal.userId(); }
    private static String displayName(FirebasePrincipal principal) { return displayName(principal, "Staff"); }
    private static String displayName(FirebasePrincipal principal, String fallback) { return principal == null || principal.displayName() == null || principal.displayName().isBlank() ? fallback : principal.displayName().trim(); }
    private static String firstNonBlank(String first, String fallback) { return first == null || first.isBlank() ? (fallback == null ? "" : fallback.trim()) : first.trim(); }
    private static String normalizeMobile(String value) { return value == null ? "" : value.replaceAll("\\D", ""); }
}
