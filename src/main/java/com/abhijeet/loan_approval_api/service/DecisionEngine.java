package com.abhijeet.loan_approval_api.service;

public final class DecisionEngine {

    public static final String APPROVED = "APPROVED";
    public static final String PENDING = "PENDING";
    public static final String REJECTED = "REJECTED";

    public record Decision(String decision, String reason) {
    }

    private DecisionEngine() {
    }

    public static Decision decide(int score, double amount) {
        if (score < 600) {
            return new Decision(REJECTED, "Credit score is below 600");
        }
        if (amount <= 500_000 || (score >= 700 && amount <= 1_000_000)) {
            return new Decision(APPROVED, "Credit score and amount are within automatic approval limits");
        }
        return new Decision(PENDING, "Amount needs manual review for this credit score");
    }

    /** Annual interest rate in percent. */
    public static double annualRate(int score) {
        if (score >= 750) {
            return 9.5;
        }
        return score >= 700 ? 10.5 : 12.0;
    }
}
