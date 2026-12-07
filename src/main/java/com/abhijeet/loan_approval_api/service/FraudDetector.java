package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.LoanApplication;
import com.abhijeet.loan_approval_api.repository.CustomerDocumentRepository;
import com.abhijeet.loan_approval_api.repository.LoanRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Rule-based fraud checks run on every application; a hit sends the loan to manual review. */
@Service
public class FraudDetector {

    static final int VELOCITY_LIMIT = 3;

    private final LoanRepository loans;
    private final CustomerDocumentRepository documents;

    public FraudDetector(LoanRepository loans, CustomerDocumentRepository documents) {
        this.loans = loans;
        this.documents = documents;
    }

    public List<String> check(String customerId, BigDecimal amount, BigDecimal monthlyIncome) {
        List<String> flags = new ArrayList<>();
        List<LoanApplication> history = loans.findByCustomerIdIn(List.of(customerId));
        LocalDateTime now = LocalDateTime.now();
        long lastDay = history.stream()
            .filter(l -> l.getCreatedAt() != null && l.getCreatedAt().isAfter(now.minusHours(24))).count();
        if (lastDay >= VELOCITY_LIMIT) {
            flags.add("VELOCITY: " + lastDay + " applications in the last 24 hours");
        }
        boolean duplicate = history.stream().anyMatch(l -> l.getCreatedAt() != null
            && l.getCreatedAt().isAfter(now.minusMinutes(10)) && l.getLoanAmount().compareTo(amount) == 0);
        if (duplicate) {
            flags.add("DUPLICATE: same amount applied for within 10 minutes");
        }
        if (monthlyIncome != null && amount.compareTo(monthlyIncome.multiply(BigDecimal.valueOf(60))) > 0) {
            flags.add("INCOME_MISMATCH: amount is more than 5 years of stated income");
        }
        if (documents.countSharedDocuments(customerId) > 0) {
            flags.add("SHARED_DOCUMENT: a document of this customer was also uploaded for another customer");
        }
        return flags;
    }
}
