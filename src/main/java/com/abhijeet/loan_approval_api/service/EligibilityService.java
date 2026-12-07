package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.LoanApplication;
import com.abhijeet.loan_approval_api.repository.LoanRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Tells a customer how much they could borrow, without creating an application. */
@Service
public class EligibilityService {

    public record Eligibility(boolean eligible, int creditScore, Double interestRate, BigDecimal maxLoanAmount,
                              BigDecimal maxMonthlyInstalment, BigDecimal existingInstalments, String reason) {
    }

    private final LoanRepository loans;
    private final AccessService access;

    public EligibilityService(LoanRepository loans, AccessService access) {
        this.loans = loans;
        this.access = access;
    }

    public Eligibility check(String customerId, BigDecimal monthlyIncome, int tenureMonths) {
        Amounts.requireText(customerId, "Customer ID");
        Amounts.require(monthlyIncome, "Monthly income");
        if (tenureMonths < 6 || tenureMonths > 360) {
            throw new IllegalArgumentException("Tenure must be between 6 and 360 months");
        }
        access.requireCustomer(customerId);
        int score = CreditScoreService.scoreFor(customerId);
        BigDecimal existing = existingInstalments(customerId);
        if (score < 600) {
            return new Eligibility(false, score, null, BigDecimal.ZERO, BigDecimal.ZERO, existing,
                "Credit score is below 600");
        }
        // At most half of the income may go to instalments (the same rule as the decision engine).
        BigDecimal room = monthlyIncome.divide(BigDecimal.valueOf(2), 2, RoundingMode.DOWN).subtract(existing);
        if (room.signum() <= 0) {
            return new Eligibility(false, score, null, BigDecimal.ZERO, BigDecimal.ZERO, existing,
                "Existing instalments already use half of the income");
        }
        double rate = DecisionEngine.annualRate(score);
        double r = rate / 1200;
        BigDecimal affordable = room.multiply(BigDecimal.valueOf((1 - Math.pow(1 + r, -tenureMonths)) / r));
        BigDecimal limit = BigDecimal.valueOf(score >= 700 ? 1_000_000 : 500_000);
        BigDecimal max = affordable.min(limit).setScale(0, RoundingMode.DOWN);
        String reason = affordable.compareTo(limit) > 0
            ? "Limited by the automatic approval limit for this credit score"
            : "Limited by income: instalments may take at most 50% of it";
        return new Eligibility(true, score, rate, max, room, existing, reason);
    }

    public RiskEngine.Risk riskPreview(String customerId, BigDecimal loanAmount, int tenureMonths,
                                       BigDecimal monthlyIncome) {
        Amounts.requireText(customerId, "Customer ID");
        Amounts.require(loanAmount, "Loan amount");
        if (tenureMonths < 6 || tenureMonths > 360) {
            throw new IllegalArgumentException("Tenure must be between 6 and 360 months");
        }
        if (monthlyIncome != null) {
            Amounts.require(monthlyIncome, "Monthly income");
        }
        access.requireCustomer(customerId);
        int score = CreditScoreService.scoreFor(customerId);
        BigDecimal instalments = existingInstalments(customerId).add(
            EmiCalculator.monthlyInstallment(loanAmount, DecisionEngine.annualRate(score), tenureMonths));
        return RiskEngine.assess(score, loanAmount, tenureMonths, monthlyIncome == null ? null : instalments,
            monthlyIncome);
    }

    private BigDecimal existingInstalments(String customerId) {
        return loans.findByCustomerIdIn(List.of(customerId)).stream()
            .filter(loan -> DecisionEngine.APPROVED.equals(loan.getDecision()) && loan.getMonthlyInstallment() != null)
            .map(LoanApplication::getMonthlyInstallment)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
