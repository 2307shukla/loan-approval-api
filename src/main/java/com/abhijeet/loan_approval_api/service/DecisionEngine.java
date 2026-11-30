package com.abhijeet.loan_approval_api.service;

import java.math.BigDecimal;

public final class DecisionEngine {

    public static final String APPROVED = "APPROVED";
    public static final String PENDING = "PENDING";
    public static final String REJECTED = "REJECTED";

    private static final BigDecimal STANDARD_LIMIT = BigDecimal.valueOf(500_000);
    private static final BigDecimal PRIME_LIMIT = BigDecimal.valueOf(1_000_000);

    public record Decision(String decision, String reason) {
    }

    private DecisionEngine() {
    }

    public static Decision decide(int score, BigDecimal amount) {
        if (score < 600) {
            return new Decision(REJECTED, "Credit score is below 600");
        }
        if (amount.compareTo(STANDARD_LIMIT) <= 0 || (score >= 700 && amount.compareTo(PRIME_LIMIT) <= 0)) {
            return new Decision(APPROVED, "Credit score and amount are within automatic approval limits");
        }
        return new Decision(PENDING, "Amount needs manual review for this credit score");
    }

    /** All monthly instalments together may take at most half of the income. */
    public static boolean affordable(BigDecimal instalments, BigDecimal monthlyIncome) {
        return instalments.multiply(BigDecimal.valueOf(2)).compareTo(monthlyIncome) <= 0;
    }

    /** Annual interest rate in percent. */
    public static double annualRate(int score) {
        if (score >= 750) {
            return 9.5;
        }
        return score >= 700 ? 10.5 : 12.0;
    }
}
