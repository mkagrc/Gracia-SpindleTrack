package com.spindletrack.welcome.service;

import com.spindletrack.security.FirebaseAdminTokenVerifier;

import com.spindletrack.common.util.FirestoreSupport;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RegistrationNotificationService {
    private static final Logger log = LoggerFactory.getLogger(RegistrationNotificationService.class);
    private static final String OUTBOX = "notificationOutbox";
    private static final String NOTIFICATIONS = "notifications";
    private final FirebaseAdminTokenVerifier firebase;

    public RegistrationNotificationService(FirebaseAdminTokenVerifier firebase) {
        this.firebase = firebase;
    }

    public record Recipient(String firebaseUid, String email, String name) {}
    public record NotificationItem(String id, String title, String body, String link, boolean read,
            LocalDateTime createdAt) {}

    public void submitted(String shopId, String shopName, Recipient applicant) {
        notify(applicant, "Application received", "Your shop application for " + shopName + " is waiting for review.",
                "/shop-registration");
        enqueueEmail(applicant, "We received your shop application for " + shopName,
                "<p>Hello " + escape(applicant.name()) + ",</p><p>Your shop application for <strong>"
                        + escape(shopName) + "</strong> was received and is waiting for platform review.</p>"
                        + "<p>You remain a customer until an administrator approves it. You can check the status in your account.</p>");
        adminAlert("New shop application: " + shopName,
                "A new shop application needs review.", "/admin/shops/" + shopId,
                "<p>A new shop application for <strong>" + escape(shopName)
                        + "</strong> is waiting for review.</p><p>Open the admin dashboard to review the documents and decide.</p>");
    }

    public void resubmitted(String shopId, String shopName, Recipient applicant) {
        notify(applicant, "Application resubmitted", "Your updated application for " + shopName + " is back in review.",
                "/shop-registration");
        adminAlert("Shop application resubmitted: " + shopName,
                "An applicant resubmitted changes for review.", "/admin/shops/" + shopId,
                "<p>The application for <strong>" + escape(shopName)
                        + "</strong> was updated and resubmitted for review.</p>");
    }

    public void decided(String shopId, String shopName, String target, String reason, Recipient applicant) {
        if (applicant == null || applicant.firebaseUid() == null) return;
        String reasonBlock = reason == null || reason.isBlank() ? "" : "<p><strong>Reason:</strong> " + escape(reason) + "</p>";
        String textReason = reason == null || reason.isBlank() ? "" : " Reason: " + reason;
        switch (target) {
            case "APPROVED" -> {
                notify(applicant, "Shop approved", shopName + " is now active.", "/owner");
                enqueueEmail(applicant, "Your shop " + shopName + " is now active",
                        "<p>Hello " + escape(applicant.name()) + ",</p><p>Your shop <strong>" + escape(shopName)
                                + "</strong> was approved and is now active. You can sign in and manage your shop.</p>");
            }
            case "CHANGES_REQUESTED" -> {
                notify(applicant, "Changes requested", reason == null || reason.isBlank()
                        ? "The administrator requested changes to " + shopName + "." : reason, "/shop-registration");
                enqueueEmail(applicant, "Changes requested for your shop application",
                        "<p>Hello " + escape(applicant.name()) + ",</p><p>The administrator requested changes to your application for <strong>"
                                + escape(shopName) + "</strong>.</p>" + reasonBlock
                                + "<p>Update your details or documents and resubmit.</p>");
            }
            case "REJECTED" -> {
                notify(applicant, "Application rejected", reason == null || reason.isBlank()
                        ? "The application for " + shopName + " was rejected." : reason, "/shop-registration");
                enqueueEmail(applicant, "Your shop application was rejected",
                        "<p>Hello " + escape(applicant.name()) + ",</p><p>Your application for <strong>" + escape(shopName)
                                + "</strong> was rejected.</p>" + reasonBlock
                                + "<p>You may update and resubmit it, or withdraw the application.</p>");
            }
            case "DEACTIVATED" -> {
                notify(applicant, "Shop deactivated", shopName + " was deactivated by the platform administrator.", "/owner");
                enqueueEmail(applicant, "Your shop " + shopName + " was deactivated",
                        "<p>Hello " + escape(applicant.name()) + ",</p><p>Your shop <strong>" + escape(shopName)
                                + "</strong> was deactivated. Contact the platform administrator for assistance.</p>");
            }
            case "ACTIVE" -> {
                notify(applicant, "Shop reactivated", shopName + " is active again.", "/owner");
                enqueueEmail(applicant, "Your shop " + shopName + " is active again",
                        "<p>Hello " + escape(applicant.name()) + ",</p><p>Your shop <strong>" + escape(shopName)
                                + "</strong> was reactivated.</p>");
            }
            default -> log.debug("registration_notification_skipped target={}", target);
        }
    }

    public List<NotificationItem> list(String firebaseUid) {
        List<NotificationItem> items = new ArrayList<>();
        for (QueryDocumentSnapshot doc : FirestoreSupport.await(firebase.firestore().collection(NOTIFICATIONS)
                .whereEqualTo("firebaseUid", firebaseUid).limit(50).get()).getDocuments()) {
            items.add(new NotificationItem(doc.getId(), doc.getString("title"), doc.getString("body"),
                    doc.getString("link"), Boolean.TRUE.equals(doc.getBoolean("read")),
                    FirestoreSupport.dateTime(doc.get("createdAt"))));
        }
        items.sort(Comparator.comparing(NotificationItem::createdAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return items.stream().limit(20).toList();
    }

    public void markRead(String firebaseUid, String notificationId) {
        DocumentReference ref = firebase.firestore().collection(NOTIFICATIONS).document(notificationId);
        DocumentSnapshot doc = FirestoreSupport.await(ref.get());
        if (!doc.exists() || !firebaseUid.equals(doc.getString("firebaseUid"))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification was not found.");
        }
        FirestoreSupport.await(ref.update("read", true));
    }

    private void notify(Recipient recipient, String title, String body, String link) {
        if (recipient == null || recipient.firebaseUid() == null) return;
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("firebaseUid", recipient.firebaseUid());
            data.put("title", title);
            data.put("body", body);
            data.put("link", link);
            data.put("read", false);
            data.put("createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            FirestoreSupport.await(firebase.firestore().collection(NOTIFICATIONS).add(data));
        } catch (RuntimeException exception) {
            log.warn("registration_notification_failed errorType={}", exception.getClass().getSimpleName());
        }
    }

    private void enqueueEmail(Recipient recipient, String subject, String html) {
        if (recipient == null || recipient.email() == null || recipient.email().isBlank()) return;
        try {
            Firestore db = firebase.firestore();
            Map<String, Object> data = new HashMap<>();
            data.put("template", "SHOP_REGISTRATION");
            data.put("recipientEmail", recipient.email());
            data.put("recipientName", recipient.name() == null || recipient.name().isBlank() ? "Shop applicant" : recipient.name());
            data.put("subject", subject);
            data.put("html", html);
            data.put("text", html.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim());
            data.put("status", "PENDING");
            data.put("attempts", 0L);
            data.put("nextAttemptAtMillis", System.currentTimeMillis());
            data.put("correlationId", "shop-" + Math.abs((subject + recipient.email()).hashCode()));
            data.put("createdAt", com.google.cloud.firestore.FieldValue.serverTimestamp());
            FirestoreSupport.await(db.collection(OUTBOX).document().create(data));
        } catch (RuntimeException exception) {
            log.warn("registration_email_enqueue_failed errorType={}", exception.getClass().getSimpleName());
        }
    }

    private void adminAlert(String title, String body, String link, String html) {
        for (Recipient admin : admins()) {
            notify(admin, title, body, link);
            enqueueEmail(admin, title, html);
        }
    }

    private List<Recipient> admins() {
        List<Recipient> admins = new ArrayList<>();
        for (QueryDocumentSnapshot doc : FirestoreSupport.await(firebase.firestore().collection("users")
                .whereEqualTo("role", "PLATFORM_ADMIN").limit(20).get()).getDocuments()) {
            if (!Boolean.TRUE.equals(doc.getBoolean("active"))) continue;
            String uid = doc.getString("firebaseUid");
            if (uid == null) continue;
            admins.add(new Recipient(uid, doc.getString("email"), doc.getString("displayName")));
        }
        return admins;
    }

    private static String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
