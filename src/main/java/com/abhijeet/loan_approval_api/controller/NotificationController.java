package com.abhijeet.loan_approval_api.controller;

import com.abhijeet.loan_approval_api.entity.Notification;
import com.abhijeet.loan_approval_api.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "Your in-app notifications about loans, documents and payments")
public class NotificationController {

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Operation(summary = "Your latest 50 notifications")
    @GetMapping
    public List<Notification> mine() {
        return notifications.mine();
    }

    @Operation(summary = "Number of unread notifications")
    @GetMapping("/unread-count")
    public Map<String, Long> unread() {
        return Map.of("unread", notifications.unreadCount());
    }

    @Operation(summary = "Mark a notification as read")
    @PutMapping("/{id}/read")
    public Notification markRead(@PathVariable Long id) {
        return notifications.markRead(id);
    }
}
