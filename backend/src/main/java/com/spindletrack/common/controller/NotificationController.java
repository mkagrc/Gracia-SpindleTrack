package com.spindletrack.common.controller;

import com.spindletrack.security.FirebasePrincipal;
import com.spindletrack.welcome.service.RegistrationNotificationService;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me/notifications")
public class NotificationController {
    private final RegistrationNotificationService notifications;

    public NotificationController(RegistrationNotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public List<RegistrationNotificationService.NotificationItem> list(
            @AuthenticationPrincipal FirebasePrincipal principal) {
        return notifications.list(principal.uid());
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<Void> markRead(@PathVariable String id,
            @AuthenticationPrincipal FirebasePrincipal principal) {
        notifications.markRead(principal.uid(), id);
        return ResponseEntity.noContent().build();
    }
}
