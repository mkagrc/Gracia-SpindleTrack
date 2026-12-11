package com.spindletrack.common.service;

import com.spindletrack.common.util.FirestoreSupport;
import com.spindletrack.security.FirebaseAdminTokenVerifier;
import com.spindletrack.security.FirebasePrincipal;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldValue;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QuerySnapshot;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Customer ratings: one rating document per order (document id = orderId), and a
 * denormalized average/count pair on the shop document so directory listings stay
 * a single read. Ratings are only accepted for CLAIMED orders owned by the caller.
 */
@Service
public class ShopRatingService {

    public static final String RATINGS = "shopRatings";
    public static final int MAX_REVIEWS = 10;

    public record RatingRequest(
            @Min(value = 1, message = "Choose between 1 and 5 stars.")
            @Max(value = 5, message = "Choose between 1 and 5 stars.")
            int stars,
            @Size(max = 300, message = "Keep your comment under 300 characters.")
            String comment) {}

    public record RatingView(Integer stars, String comment, Instant createdAt, Instant updatedAt) {}

    public record ReviewView(String customerName, int stars, String comment, Instant createdAt) {}

    public record ShopRatingSummary(Double average, int count, List<ReviewView> reviews) {}

    private final FirebaseAdminTokenVerifier firebase;

    public ShopRatingService(FirebaseAdminTokenVerifier firebase) {
        this.firebase = firebase;
    }

    /** The signed-in customer's own rating for one of their orders, if any. */
    public Optional<RatingView> myRating(FirebasePrincipal principal, String orderId) {
        Firestore db = firebase.firestore();
        DocumentSnapshot order = FirestoreSupport.await(db.collection("orders").document(orderId).get());
        if (!order.exists() || !principal.uid().equals(order.getString("customerUserId"))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order was not found.");
        }
        DocumentSnapshot rating = FirestoreSupport.await(db.collection(RATINGS).document(orderId).get());
        return rating.exists() ? Optional.of(view(rating)) : Optional.empty();
    }

    /** Creates or replaces the caller's rating for a claimed order. */
    public RatingView rate(FirebasePrincipal principal, String orderId, RatingRequest request) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A rating is required.");
        }
        int stars = request.stars();
        String comment = request.comment() == null ? "" : request.comment().trim();
        if (comment.length() > 300) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Keep your comment under 300 characters.");
        }

        Firestore db = firebase.firestore();
        DocumentReference orderRef = db.collection("orders").document(orderId);
        DocumentReference ratingRef = db.collection(RATINGS).document(orderId);

        return FirestoreSupport.transact(db, tx -> {
            DocumentSnapshot order = FirestoreSupport.await(tx.get(orderRef));
            if (!order.exists() || !principal.uid().equals(order.getString("customerUserId"))) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order was not found.");
            }
            if (!"CLAIMED".equals(order.getString("stage"))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Ratings open once the order is claimed.");
            }
            String shopId = order.getString("shopId");
            if (shopId == null || shopId.isBlank()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is not linked to a shop.");
            }

            DocumentSnapshot existing = FirestoreSupport.await(tx.get(ratingRef));
            DocumentReference shopRef = db.collection("shops").document(shopId);
            DocumentSnapshot shop = FirestoreSupport.await(tx.get(shopRef));
            if (!shop.exists()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The shop is no longer available.");
            }

            boolean update = existing.exists();
            int previousStars = update && existing.getLong("stars") != null
                    ? existing.getLong("stars").intValue() : 0;
            int count = countOf(shop);
            double average = averageOf(shop) == null ? 0.0 : averageOf(shop);
            int nextCount;
            double nextAverage;
            if (update) {
                nextCount = Math.max(count, 1);
                nextAverage = nextCount == 0 ? stars : ((average * count) - previousStars + stars) / nextCount;
            } else {
                nextCount = count + 1;
                nextAverage = ((average * count) + stars) / nextCount;
            }
            nextAverage = Math.round(nextAverage * 100.0) / 100.0;

            Map<String, Object> values = new HashMap<>();
            values.put("orderId", orderId);
            values.put("shopId", shopId);
            values.put("customerUserId", principal.uid());
            values.put("customerName", displayName(principal));
            values.put("stars", stars);
            values.put("comment", comment);
            values.put("updatedAt", FieldValue.serverTimestamp());
            if (update) {
                tx.update(ratingRef, values);
            } else {
                values.put("createdAt", FieldValue.serverTimestamp());
                tx.set(ratingRef, values);
            }
            tx.update(shopRef, Map.of("ratingAverage", nextAverage, "ratingCount", nextCount));

            Instant createdAt = update ? instant(existing.get("createdAt")) : Instant.now();
            return new RatingView(stars, comment, createdAt, Instant.now());
        });
    }

    /** Public rating summary for a shop, newest reviews first. */
    public ShopRatingSummary shopSummary(String shopId) {
        if (shopId == null || shopId.isBlank() || shopId.contains("/")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop was not found.");
        }
        Firestore db = firebase.firestore();
        QuerySnapshot snapshot = FirestoreSupport.await(
                db.collection(RATINGS).whereEqualTo("shopId", shopId).get());

        List<DocumentSnapshot> rows = new ArrayList<>(snapshot.getDocuments());
        rows.sort(Comparator.comparing((DocumentSnapshot row) -> instant(row.get("createdAt")),
                Comparator.nullsLast(Comparator.reverseOrder())));

        int count = rows.size();
        double total = 0;
        for (DocumentSnapshot row : rows) {
            total += starsOf(row);
        }
        Double average = count == 0 ? null : Math.round((total / count) * 100.0) / 100.0;

        List<ReviewView> reviews = rows.stream()
                .limit(MAX_REVIEWS)
                .map(row -> new ReviewView(
                        text(row.getString("customerName"), "Customer"),
                        starsOf(row),
                        text(row.getString("comment"), ""),
                        instant(row.get("createdAt"))))
                .toList();
        return new ShopRatingSummary(average, count, reviews);
    }

    public static Double averageOf(DocumentSnapshot shop) {
        Double value = shop.getDouble("ratingAverage");
        return value == null ? null : Math.round(value * 100.0) / 100.0;
    }

    public static int countOf(DocumentSnapshot shop) {
        Long value = shop.getLong("ratingCount");
        return value == null ? 0 : Math.max(value.intValue(), 0);
    }

    private static RatingView view(DocumentSnapshot rating) {
        return new RatingView(
                starsOf(rating),
                text(rating.getString("comment"), ""),
                instant(rating.get("createdAt")),
                instant(rating.get("updatedAt")));
    }

    private static int starsOf(DocumentSnapshot rating) {
        Long value = rating.getLong("stars");
        return value == null ? 0 : value.intValue();
    }

    private static String displayName(FirebasePrincipal principal) {
        String name = principal.displayName();
        return name == null || name.isBlank() ? "Customer" : name.trim();
    }

    private static String text(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static Instant instant(Object value) {
        var dateTime = FirestoreSupport.dateTime(value);
        return dateTime == null ? null : dateTime.toInstant(ZoneOffset.UTC);
    }
}
