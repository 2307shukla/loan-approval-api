package com.abhijeet.loan_approval_api.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Append-only record of one state-changing API call: who, what and the outcome. */
@Entity
@Table(name = "audit_events")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String actor;
    private String method;
    private String path;
    private Integer status;
    private String requestId;
    private LocalDateTime createdAt;

    protected AuditEvent() {
    }

    public AuditEvent(String actor, String method, String path, int status, String requestId) {
        this.actor = actor;
        this.method = method;
        this.path = path;
        this.status = status;
        this.requestId = requestId;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getActor() { return actor; }
    public String getMethod() { return method; }
    public String getPath() { return path; }
    public Integer getStatus() { return status; }
    public String getRequestId() { return requestId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
