package com.abhijeet.loan_approval_api.repository;

import com.abhijeet.loan_approval_api.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findTop50ByRecipientOrderByIdDesc(String recipient);

    long countByRecipientAndReadFalse(String recipient);
}
