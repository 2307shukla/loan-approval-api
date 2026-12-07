package com.abhijeet.loan_approval_api.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Scores how risky a loan is (0 = safest, 100 = riskiest) and explains why. */
public final class RiskEngine {

    public static final String LOW = "LOW";
    public static final String MEDIUM = "MEDIUM";
    public static final String HIGH = "HIGH";

    public record Risk(int score, String grade, List<String> factors) {
    }

    private RiskEngine() {
    }

    /**
     * @param instalments all monthly instalments including this loan, or null when income is unknown
     * @param monthlyIncome null when the applicant did not state an income
     */
    public static Risk assess(int creditScore, BigDecimal amount, int tenureMonths,
                              BigDecimal instalments, BigDecimal monthlyIncome) {
        List<String> factors = new ArrayList<>();
        // Credit score carries most of the weight: 900 adds 0 points, 300 adds 60.
        int score = (int) Math.round((900 - Math.max(300, Math.min(900, creditScore))) / 10.0);
        if (creditScore < 650) {
            factors.add("Low credit score (" + creditScore + ")");
        }
        if (monthlyIncome == null || monthlyIncome.signum() <= 0) {
            score += 10;
            factors.add("Income not stated");
        } else {
            double dti = instalments.divide(monthlyIncome, 4, RoundingMode.HALF_UP).doubleValue();
            if (dti > 0.4) {
                score += 20;
                factors.add("Instalments take " + Math.round(dti * 100) + "% of income");
            } else if (dti > 0.3) {
                score += 10;
                factors.add("Instalments take " + Math.round(dti * 100) + "% of income");
            }
            double yearsOfIncome = amount.divide(monthlyIncome.multiply(BigDecimal.valueOf(12)), 4,
                RoundingMode.HALF_UP).doubleValue();
            if (yearsOfIncome > 3) {
                score += 10;
                factors.add("Loan is more than 3 years of income");
            }
        }
        if (tenureMonths > 240) {
            score += 5;
            factors.add("Very long tenure (" + tenureMonths + " months)");
        }
        score = Math.min(100, score);
        String grade = score < 25 ? LOW : score < 50 ? MEDIUM : HIGH;
        if (factors.isEmpty()) {
            factors.add("No risk factors found");
        }
        return new Risk(score, grade, factors);
    }
}
