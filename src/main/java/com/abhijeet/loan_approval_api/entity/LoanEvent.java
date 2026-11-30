package com.abhijeet.loan_approval_api.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Append-only audit record of a loan decision. */
@Entity
@Table(name = "loan_events", indexes = @Index(columnList = "loanId"))
public class LoanEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long loanId;
    private String decision;
    private String actor;
    private String note;
    private LocalDateTime createdAt;

    protected LoanEvent() {
    }

    public LoanEvent(Long loanId, String decision, String actor, String note) {
        this.loanId = loanId;
        this.decision = decision;
        this.actor = actor;
        this.note = note;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getLoanId() { return loanId; }
    public String getDecision() { return decision; }
    public String getActor() { return actor; }
    public String getNote() { return note; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
