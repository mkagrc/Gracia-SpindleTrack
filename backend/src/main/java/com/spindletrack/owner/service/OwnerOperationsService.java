package com.spindletrack.owner.service;

import com.spindletrack.security.FirebaseAdminTokenVerifier;
import com.spindletrack.security.FirebasePrincipal;

import com.spindletrack.common.util.OrderPricing;
import com.spindletrack.common.util.Money;
import com.spindletrack.common.util.FirestoreSupport;
import com.spindletrack.common.service.ShopServiceCatalog;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OwnerOperationsService {
    private static final Logger log = LoggerFactory.getLogger(OwnerOperationsService.class);
    private static final String ORDERS = "orders";
    private static final String OUTBOX = "notificationOutbox";
    private static final int HISTORY_BATCH_SIZE = 30;
    private static final int HISTORY_ROW_LIMIT = 50;
    private final FirebaseAdminTokenVerifier firebase;

    public OwnerOperationsService(FirebaseAdminTokenVerifier firebase) { this.firebase = firebase; }

    public record UnclaimedOrder(String id, String orderCode, String customerName, BigDecimal kilos,
            BigDecimal totalPrice, Instant readyAt, Instant unclaimedAt, String unit, String billingType,
            BigDecimal actualWeightKg) {
        @JsonProperty("quantity") public BigDecimal quantity() { return kilos; }
        @JsonProperty("quantityUnit") public String quantityUnit() { return unit; }
        public UnclaimedOrder(String id, String orderCode, String customerName, BigDecimal kilos,
                BigDecimal totalPrice, Instant readyAt, Instant unclaimedAt, String unit) {
            this(id, orderCode, customerName, kilos, totalPrice, readyAt, unclaimedAt, unit, OrderPricing.billingType(null, unit), null);
        }
    }
    public record ReadyOrder(String id, String orderCode, String customerName, BigDecimal kilos,
            BigDecimal totalPrice, String paymentStatus, Instant readyAt, boolean overdue, String unit,
            String billingType, BigDecimal actualWeightKg) {
        @JsonProperty("quantity") public BigDecimal quantity() { return kilos; }
        @JsonProperty("quantityUnit") public String quantityUnit() { return unit; }
        public ReadyOrder(String id, String orderCode, String customerName, BigDecimal kilos,
                BigDecimal totalPrice, String paymentStatus, Instant readyAt, boolean overdue, String unit) {
            this(id, orderCode, customerName, kilos, totalPrice, paymentStatus, readyAt, overdue, unit, OrderPricing.billingType(null, unit), null);
        }
    }
    public record ClaimedOrder(String id, String orderCode, String customerName, BigDecimal kilos,
            BigDecimal totalPrice, String paymentStatus, Instant claimedAt, String unit,
            String billingType, BigDecimal actualWeightKg) {
        @JsonProperty("quantity") public BigDecimal quantity() { return kilos; }
        @JsonProperty("quantityUnit") public String quantityUnit() { return unit; }
        public ClaimedOrder(String id, String orderCode, String customerName, BigDecimal kilos,
                BigDecimal totalPrice, String paymentStatus, Instant claimedAt, String unit) {
            this(id, orderCode, customerName, kilos, totalPrice, paymentStatus, claimedAt, unit, OrderPricing.billingType(null, unit), null);
        }
    }
    public record ReadyAndClaimedResult(List<ReadyOrder> unclaimed, List<ClaimedOrder> claimed) {}
    public record DailyMetric(String date, int orderCount, BigDecimal income, int paidOrderCount) {
        public DailyMetric(String date, int orderCount, BigDecimal income) { this(date, orderCount, income, 0); }
    }
    public record MonthlyMetric(String month, int orderCount, BigDecimal income, int paidOrderCount) {
        public MonthlyMetric(String month, int orderCount, BigDecimal income) { this(month, orderCount, income, 0); }
    }
    public record PaymentMethodTotal(String method, int count, BigDecimal amount) {}
    public record ReportTransaction(String orderCode, String customerName, String serviceName,
            String paymentMethod, BigDecimal amount, Instant paidAt) {}
    public record OwnerReport(DailyMetric today, MonthlyMetric thisMonth, List<DailyMetric> busiestDays,
            List<DailyMetric> daily, List<MonthlyMetric> monthly, String from, String to, int year, String timezone,
            DailyMetric yesterday, BigDecimal rangeIncome, int rangePaidOrders, BigDecimal averageOrderValue,
            List<PaymentMethodTotal> paymentMethods, List<ReportTransaction> transactions) {
        public OwnerReport(DailyMetric today, MonthlyMetric thisMonth, List<DailyMetric> busiestDays,
                List<DailyMetric> daily, List<MonthlyMetric> monthly, String from, String to, int year, String timezone) {
            this(today, thisMonth, busiestDays, daily, monthly, from, to, year, timezone,
                    null, BigDecimal.ZERO, 0, BigDecimal.ZERO, List.of(), List.of());
        }
        public OwnerReport(DailyMetric today, MonthlyMetric thisMonth, List<DailyMetric> busiestDays) {
            this(today, thisMonth, busiestDays, List.of(), List.of(), null, null, 0, "Asia/Manila");
        }
    }
    public List<UnclaimedOrder> unclaimed(FirebasePrincipal principal) {
        String shopId = unclaimedShop(principal);
        Firestore db = firebase.firestore();
        requireActive(db, shopId);
        QuerySnapshot snapshot = FirestoreSupport.await(db.collection(ORDERS).whereEqualTo("shopId", shopId).get());
        List<UnclaimedOrder> result = new ArrayList<>();
        for (DocumentSnapshot order : snapshot.getDocuments()) {
            if (isDeleted(order)) continue;
            if (!shopId.equals(order.getString("shopId")) || !Boolean.TRUE.equals(order.getBoolean("unclaimed"))
                    || !"READY".equals(order.getString("stage"))) continue;
            result.add(new UnclaimedOrder(order.getId(), order.getString("orderCode"), order.getString("customerName"),
                    orderQuantity(order), Money.fromFirestore(order.get("totalPriceCentavos"), order.get("totalPrice")),
                    instant(order.get("readyAt")), instant(order.get("unclaimedAt")), orderUnit(order),
                    orderBillingType(order), OrderPricing.decimal(order.get("actualWeightKg"))));
        }
        result.sort(Comparator.comparing(UnclaimedOrder::unclaimedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(UnclaimedOrder::id));
        return result;
    }

    /**
     * Returns all READY orders (regardless of paymentStatus) as unclaimed,
     * and all CLAIMED orders, both scoped strictly to the caller's shop.
     * readyAt is taken from the stage history (READY entry), not from createdAt.
     * overdue = readyAt is 3 or more days ago (or unclaimedAt is 3+ days if readyAt absent).
     */
    public ReadyAndClaimedResult readyOrders(FirebasePrincipal principal) {
        String shopId = unclaimedShop(principal);
        Firestore db = firebase.firestore();
        requireActive(db, shopId);
        QuerySnapshot snapshot = FirestoreSupport.await(db.collection(ORDERS).whereEqualTo("shopId", shopId)
                .whereIn("stage", List.of("READY", "CLAIMED")).get());

        // Build a map of orderId -> READY changedAt and orderId -> CLAIMED changedAt from history,
        // reading only the history rows for the orders in this result set.
        Map<String, Instant> readyAtByOrder = new HashMap<>();
        Map<String, Instant> claimedAtByOrder = new HashMap<>();
        List<String> orderIds = snapshot.getDocuments().stream().filter(order -> !isDeleted(order))
                .map(DocumentSnapshot::getId).toList();
        for (int start = 0; start < orderIds.size(); start += HISTORY_BATCH_SIZE) {
            List<String> batch = orderIds.subList(start, Math.min(start + HISTORY_BATCH_SIZE, orderIds.size()));
            QuerySnapshot historyRows = FirestoreSupport.await(db.collection("orderStageHistory")
                    .whereIn("orderId", batch).get());
            for (DocumentSnapshot row : historyRows.getDocuments()) {
                if (!shopId.equals(row.getString("shopId"))) continue;
                String stage = row.getString("stage");
                String orderId = row.getString("orderId");
                if (orderId == null) continue;
                Instant ts = instant(row.get("changedAt"));
                if ("READY".equals(stage)) {
                    // Keep the latest READY entry if there are multiple
                    readyAtByOrder.merge(orderId, ts == null ? Instant.EPOCH : ts, (a, b) -> a.isAfter(b) ? a : b);
                } else if ("CLAIMED".equals(stage)) {
                    claimedAtByOrder.merge(orderId, ts == null ? Instant.EPOCH : ts, (a, b) -> a.isAfter(b) ? a : b);
                }
            }
        }

        Instant threeDaysAgo = Instant.now().minusSeconds(3L * 24 * 60 * 60);
        List<ReadyOrder> unclaimed = new ArrayList<>();
        List<ClaimedOrder> claimed = new ArrayList<>();

        for (DocumentSnapshot order : snapshot.getDocuments()) {
            if (isDeleted(order)) continue;
            if (!shopId.equals(order.getString("shopId"))) continue;
            String stage = order.getString("stage");
            String id = order.getId();
            String orderCode = order.getString("orderCode");
            String customerName = order.getString("customerName");
            BigDecimal kilos = orderQuantity(order);
            BigDecimal totalPrice = orderPrice(order);
            String paymentStatus = normalizePaymentStatus(order.getString("paymentStatus"));
            String unit = orderUnit(order);
            String billingType = orderBillingType(order);
            BigDecimal actualWeightKg = OrderPricing.decimal(order.get("actualWeightKg"));

            if ("READY".equals(stage)) {
                Instant readyAt = readyAtByOrder.get(id);
                // Fall back to unclaimedAt then createdAt when history is absent
                if (readyAt == null || readyAt.equals(Instant.EPOCH)) {
                    readyAt = instant(order.get("unclaimedAt"));
                }
                if (readyAt == null) readyAt = instant(order.get("createdAt"));
                boolean overdue = readyAt != null && !readyAt.isAfter(threeDaysAgo);
                unclaimed.add(new ReadyOrder(id, orderCode, customerName, kilos, totalPrice,
                        paymentStatus, readyAt, overdue, unit, billingType, actualWeightKg));
            } else if ("CLAIMED".equals(stage)) {
                Instant claimedAt = claimedAtByOrder.get(id);
                if (claimedAt == null) claimedAt = instant(order.get("updatedAt"));
                claimed.add(new ClaimedOrder(id, orderCode, customerName, kilos, totalPrice,
                        paymentStatus, claimedAt, unit, billingType, actualWeightKg));
            }
        }

        // Unclaimed: oldest readyAt first (null last); Claimed: newest claimedAt first
        unclaimed.sort(Comparator.comparing(ReadyOrder::readyAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ReadyOrder::id));
        claimed.sort(Comparator.comparing(ClaimedOrder::claimedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ClaimedOrder::id));

        return new ReadyAndClaimedResult(List.copyOf(unclaimed), List.copyOf(claimed));
    }

        public OwnerReport report(FirebasePrincipal principal) {
        return report(principal, null, null, null, null);
    }

    public OwnerReport report(FirebasePrincipal principal, LocalDate from, LocalDate to, Integer year, String timezone) {
        String shopId = ownerShop(principal);
        ZoneId zone;
        try {
            zone = ZoneId.of(timezone == null || timezone.isBlank() ? "Asia/Manila" : timezone);
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown timezone.");
        }
        LocalDate today = LocalDate.now(zone);
        LocalDate rangeTo = to == null ? today : to;
        LocalDate rangeFrom = from == null ? rangeTo.minusDays(29) : from;
        if (rangeFrom.isAfter(rangeTo)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The start date must not be after the end date.");
        if (ChronoUnit.DAYS.between(rangeFrom, rangeTo) > 366) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The date range may not exceed 367 days.");
        int reportYear = year == null ? today.getYear() : year;
        if (reportYear < 2000 || reportYear > 2100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Year is out of range.");

        Firestore db = firebase.firestore();
        requireActive(db, shopId);
        Map<LocalDate, Integer> ordersByDay = new HashMap<>();
        Map<LocalDate, BigDecimal> incomeByDay = new HashMap<>();
        Map<LocalDate, Integer> paidOrdersByDay = new HashMap<>();
        Map<YearMonth, Integer> ordersByMonth = new HashMap<>();
        Map<YearMonth, BigDecimal> incomeByMonth = new HashMap<>();
        Map<YearMonth, Integer> paidOrdersByMonth = new HashMap<>();
        Map<String, Integer> paidCountByMethod = new HashMap<>();
        Map<String, BigDecimal> paidAmountByMethod = new HashMap<>();
        Map<String, DocumentSnapshot> ordersById = new HashMap<>();
        List<ReportTransaction> transactions = new ArrayList<>();
        BigDecimal rangeIncome = BigDecimal.ZERO;
        int rangePaidOrders = 0;
        LocalDate yesterday = today.minusDays(1);

        QuerySnapshot orders = FirestoreSupport.await(db.collection(ORDERS).whereEqualTo("shopId", shopId).get());
        for (DocumentSnapshot order : orders.getDocuments()) {
            if (isDeleted(order)) continue;
            ordersById.put(order.getId(), order);
            LocalDateTime created = FirestoreSupport.dateTime(order.get("createdAt"));
            if (created == null) continue;
            LocalDate date = localDate(created, zone);
            ordersByDay.merge(date, 1, Integer::sum);
            ordersByMonth.merge(YearMonth.from(date), 1, Integer::sum);
        }
        QuerySnapshot payments = FirestoreSupport.await(db.collection("payments").whereEqualTo("shopId", shopId).get());
        for (DocumentSnapshot payment : payments.getDocuments()) {
            if (!"PAID".equals(payment.getString("status"))) continue;
            String paymentOrderId = payment.getString("orderId");
            if (paymentOrderId != null && !paymentOrderId.isBlank() && !ordersById.containsKey(paymentOrderId)) continue;
            LocalDateTime paidAt = FirestoreSupport.dateTime(payment.get("paidAt"));
            if (paidAt == null) paidAt = FirestoreSupport.dateTime(payment.get("updatedAt"));
            if (paidAt == null) paidAt = FirestoreSupport.dateTime(payment.get("createdAt"));
            if (paidAt == null) continue;
            BigDecimal amount = Money.fromFirestore(payment.get("amountCentavos"), payment.get("amount"));
            LocalDate date = localDate(paidAt, zone);
            YearMonth month = YearMonth.from(date);
            incomeByDay.merge(date, amount, BigDecimal::add);
            incomeByMonth.merge(month, amount, BigDecimal::add);
            paidOrdersByDay.merge(date, 1, Integer::sum);
            paidOrdersByMonth.merge(month, 1, Integer::sum);
            if (date.isBefore(rangeFrom) || date.isAfter(rangeTo)) continue;
            DocumentSnapshot order = payment.getString("orderId") == null ? null : ordersById.get(payment.getString("orderId"));
            String method = payment.getString("method");
            if (method == null || method.isBlank()) method = order == null ? null : order.getString("paymentMethod");
            if (method == null || method.isBlank()) method = "OTHER";
            paidCountByMethod.merge(method, 1, Integer::sum);
            paidAmountByMethod.merge(method, amount, BigDecimal::add);
            rangeIncome = rangeIncome.add(amount);
            rangePaidOrders++;
            if (order != null) {
                transactions.add(new ReportTransaction(order.getString("orderCode"), order.getString("customerName"),
                        order.getString("serviceName"), method, amount, paidAt.toInstant(ZoneOffset.UTC)));
            } else {
                transactions.add(new ReportTransaction(null, null, null, method, amount, paidAt.toInstant(ZoneOffset.UTC)));
            }
        }
        transactions.sort(Comparator.comparing(ReportTransaction::paidAt, Comparator.nullsLast(Comparator.reverseOrder())));

        List<DailyMetric> daily = new ArrayList<>();
        for (LocalDate d = rangeFrom; !d.isAfter(rangeTo); d = d.plusDays(1)) {
            daily.add(new DailyMetric(d.toString(), ordersByDay.getOrDefault(d, 0),
                    incomeByDay.getOrDefault(d, BigDecimal.ZERO), paidOrdersByDay.getOrDefault(d, 0)));
        }
        List<MonthlyMetric> monthly = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            YearMonth ym = YearMonth.of(reportYear, month);
            monthly.add(new MonthlyMetric(ym.toString(), ordersByMonth.getOrDefault(ym, 0),
                    incomeByMonth.getOrDefault(ym, BigDecimal.ZERO), paidOrdersByMonth.getOrDefault(ym, 0)));
        }
        List<DailyMetric> busiest = new ArrayList<>();
        for (LocalDate d = today.minusDays(29); !d.isAfter(today); d = d.plusDays(1)) {
            int count = ordersByDay.getOrDefault(d, 0);
            if (count > 0) busiest.add(new DailyMetric(d.toString(), count,
                    incomeByDay.getOrDefault(d, BigDecimal.ZERO), paidOrdersByDay.getOrDefault(d, 0)));
        }
        busiest.sort(Comparator.comparingInt(DailyMetric::orderCount).reversed().thenComparing(DailyMetric::date));
        List<PaymentMethodTotal> paymentMethods = new ArrayList<>();
        paidAmountByMethod.forEach((method, amount) ->
                paymentMethods.add(new PaymentMethodTotal(method, paidCountByMethod.getOrDefault(method, 0), amount)));
        paymentMethods.sort(Comparator.comparing(PaymentMethodTotal::amount).reversed());
        BigDecimal averageOrderValue = rangePaidOrders == 0 ? BigDecimal.ZERO
                : rangeIncome.divide(BigDecimal.valueOf(rangePaidOrders), 2, java.math.RoundingMode.HALF_UP);
        YearMonth thisMonth = YearMonth.from(today);
        return new OwnerReport(
                new DailyMetric(today.toString(), ordersByDay.getOrDefault(today, 0),
                        incomeByDay.getOrDefault(today, BigDecimal.ZERO), paidOrdersByDay.getOrDefault(today, 0)),
                new MonthlyMetric(thisMonth.toString(), ordersByMonth.getOrDefault(thisMonth, 0),
                        incomeByMonth.getOrDefault(thisMonth, BigDecimal.ZERO), paidOrdersByMonth.getOrDefault(thisMonth, 0)),
                List.copyOf(busiest.stream().limit(5).toList()), List.copyOf(daily), List.copyOf(monthly),
                rangeFrom.toString(), rangeTo.toString(), reportYear, zone.getId(),
                new DailyMetric(yesterday.toString(), ordersByDay.getOrDefault(yesterday, 0),
                        incomeByDay.getOrDefault(yesterday, BigDecimal.ZERO), paidOrdersByDay.getOrDefault(yesterday, 0)),
                rangeIncome, rangePaidOrders, averageOrderValue, List.copyOf(paymentMethods), List.copyOf(transactions));
    }

    private static LocalDate localDate(LocalDateTime utcDateTime, ZoneId zone) {
        return utcDateTime.atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDate();
    }

    @Scheduled(cron = "${spindletrack.unclaimed.cron:0 10 0 * * *}", zone = "UTC")
    public void scanUnclaimedDaily() {
        String correlationId = UUID.randomUUID().toString();
        try {
            Firestore db = firebase.firestore();
            QuerySnapshot ready = FirestoreSupport.await(db.collection(ORDERS).whereEqualTo("stage", "READY").get());
            LocalDateTime cutoff = LocalDateTime.now(ZoneOffset.UTC).minusDays(3);
            int marked = 0;
            for (QueryDocumentSnapshot candidate : ready.getDocuments()) {
                try {
                    if (isDeleted(candidate)) continue;
                    LocalDateTime readyAt = FirestoreSupport.dateTime(candidate.get("readyAt"));
                    if (readyAt == null) readyAt = findReadyTime(db, candidate);
                    if (readyAt == null || readyAt.isAfter(cutoff)) continue;
                    if (markUnclaimed(db, candidate.getId(), candidate.getString("shopId"), readyAt)) marked++;
                } catch (RuntimeException exception) {
                    log.error("unclaimed_scan_order_failed correlationId={} errorType={}", correlationId,
                            exception.getClass().getSimpleName());
                }
            }
            if (marked > 0) log.info("unclaimed_scan_completed correlationId={} markedCount={}", correlationId, marked);
        } catch (RuntimeException exception) {
            log.error("scheduled_job_failed job=unclaimed-scan correlationId={} errorType={}",
                    correlationId, exception.getClass().getSimpleName());
        }
    }

    private boolean markUnclaimed(Firestore db, String orderId, String shopId, LocalDateTime readyAt) {
        if (shopId == null || shopId.isBlank()) return false;
        DocumentReference order = db.collection(ORDERS).document(orderId);
        String eventId = orderId + "_UNCLAIMED";
        DocumentReference event = db.collection(OUTBOX).document(eventId);
        String correlationId = UUID.randomUUID().toString();
        return FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot current = FirestoreSupport.await(tx.get(order));
            if (!current.exists() || isDeleted(current) || !shopId.equals(current.getString("shopId"))
                    || !"READY".equals(current.getString("stage"))
                    || Boolean.TRUE.equals(current.getBoolean("unclaimed"))) return false;
            tx.update(order, Map.of("unclaimed", true, "unclaimedAt", com.google.cloud.firestore.FieldValue.serverTimestamp()));
            String customerId = current.getString("customerUserId");
            if (customerId != null && !customerId.isBlank()) {
                Map<String, Object> values = new HashMap<>();
                values.put("eventId", eventId); values.put("eventType", "UNCLAIMED"); values.put("shopId", shopId);
                values.put("correlationId", correlationId);
                values.put("orderId", orderId); values.put("customerUserId", customerId); values.put("status", "PENDING");
                values.put("attempts", 0); values.put("nextAttemptAtMillis", System.currentTimeMillis());
                values.put("createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
                tx.create(event, values);
            }
            return true;
        });
    }

    private static LocalDateTime findReadyTime(Firestore db, DocumentSnapshot order) {
        String shopId = order.getString("shopId");
        if (shopId == null) return null;
        QuerySnapshot history = FirestoreSupport.await(db.collection("orderStageHistory")
                .whereEqualTo("shopId", shopId).whereEqualTo("orderId", order.getId())
                .orderBy("changedAt", Query.Direction.DESCENDING).limit(HISTORY_ROW_LIMIT).get());
        LocalDateTime readyAt = null;
        for (DocumentSnapshot row : history.getDocuments()) if ("READY".equals(row.getString("stage"))) {
            LocalDateTime changed = FirestoreSupport.dateTime(row.get("changedAt"));
            if (changed != null && (readyAt == null || changed.isAfter(readyAt))) readyAt = changed;
        }
        return readyAt;
    }

    private static void requireActive(Firestore db, String shopId) {
        ShopServiceCatalog.requireActiveShop(FirestoreSupport.await(db.collection("shops").document(shopId).get()));
    }
    private static boolean isDeleted(DocumentSnapshot order) {
        return order != null && order.get("deletedAt") != null;
    }
    private static String ownerShop(FirebasePrincipal principal) {
        if (principal == null || !"OWNER".equals(principal.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Owner access is required.");
        if (principal.shopId() == null || principal.shopId().isBlank()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not linked to a shop.");
        return principal.shopId();
    }
    private static String unclaimedShop(FirebasePrincipal principal) {
        if (principal == null || !List.of("OWNER", "STAFF").contains(principal.role()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Owner or staff access is required.");
        if (principal.shopId() == null || principal.shopId().isBlank())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not linked to a shop.");
        return principal.shopId();
    }
    private static BigDecimal decimal(Object value) {
        BigDecimal parsed = OrderPricing.decimal(value);
        return parsed == null ? BigDecimal.ZERO : parsed;
    }
    private static Instant instant(Object value) {
        LocalDateTime dateTime = FirestoreSupport.dateTime(value);
        return dateTime == null ? null : dateTime.toInstant(ZoneOffset.UTC);
    }
    private static BigDecimal orderQuantity(DocumentSnapshot order) {
        Object quantityField = order.get("quantity");
        Object kilosField = order.get("kilos");
        Object raw = quantityField != null ? quantityField : kilosField;
        BigDecimal parsed = OrderPricing.decimal(raw);
        return parsed == null ? null : parsed.setScale(2, java.math.RoundingMode.HALF_UP);
    }
    private static BigDecimal orderPrice(DocumentSnapshot order) {
        return Money.fromFirestore(order.get("totalPriceCentavos"), order.get("totalPrice"));
    }
    private static String orderUnit(DocumentSnapshot order) {
        String unit = order.getString("quantityUnit");
        if (unit == null || unit.isBlank()) unit = order.getString("unit");
        return unit == null || unit.isBlank() ? "kg" : unit;
    }
    private static String orderBillingType(DocumentSnapshot order) {
        if (order.get("service") instanceof Map<?, ?> service && service.get("billingType") instanceof String configured && !configured.isBlank()) {
            return OrderPricing.billingType(configured, null);
        }
        String unit = order.getString("quantityUnit");
        if (unit == null || unit.isBlank()) unit = order.getString("unit");
        if (unit != null && !unit.isBlank()) return OrderPricing.billingType(null, unit);
        return order.get("kilos") != null || order.get("quantity") != null ? "PER_KG" : null;
    }
    private static String normalizePaymentStatus(String status) {
        return "PAID".equals(status) || "PENDING".equals(status) ? status : "UNPAID";
    }
}
