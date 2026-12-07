package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.Notification;
import com.abhijeet.loan_approval_api.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** In-app notifications. Each user only ever reads and marks their own. */
@Service
public class NotificationService {

    private final NotificationRepository notifications;
    private final AccessService access;

    public NotificationService(NotificationRepository notifications, AccessService access) {
        this.notifications = notifications;
        this.access = access;
    }

    public void notify(String recipient, String title, String message) {
        if (recipient == null || recipient.isBlank()) {
            return;
        }
        String text = message == null ? "" : message.length() > 500 ? message.substring(0, 500) : message;
        notifications.save(new Notification(recipient, title, text));
    }

    public List<Notification> mine() {
        return notifications.findTop50ByRecipientOrderByIdDesc(access.username());
    }

    public long unreadCount() {
        return notifications.countByRecipientAndReadFalse(access.username());
    }

    @Transactional
    public Notification markRead(Long id) {
        Notification notification = notifications.findById(id)
            .filter(n -> n.getRecipient().equals(access.username()))
            .orElseThrow(() -> AccessService.notFound("Notification not found"));
        notification.markRead();
        return notification;
    }
}
