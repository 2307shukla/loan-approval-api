package com.abhijeet.loan_approval_api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/** In-app message to one user about their loans, documents or payments. */
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @JsonIgnore
    private String recipient;
    private String title;
    private String message;
    @Column(name = "is_read")
    private Boolean read;
    private LocalDateTime createdAt;

    protected Notification() {
    }

    public Notification(String recipient, String title, String message) {
        this.recipient = recipient;
        this.title = title;
        this.message = message;
        this.read = false;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getRecipient() { return recipient; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public Boolean getRead() { return read; }
    public void markRead() { this.read = true; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
