package com.abhijeet.loan_approval_api.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public final class EmiCalculator {

    public record Instalment(int month, BigDecimal payment, BigDecimal principal, BigDecimal interest,
                             BigDecimal balance) {
    }

    private EmiCalculator() {
    }

    public static BigDecimal monthlyInstallment(BigDecimal principal, double annualRate, int months) {
        double r = annualRate / 1200;
        // The annuity factor needs a power function; money itself stays in BigDecimal.
        return money(principal.multiply(BigDecimal.valueOf(r / (1 - Math.pow(1 + r, -months)))));
    }

    public static List<Instalment> schedule(BigDecimal principal, double annualRate, int months) {
        BigDecimal emi = monthlyInstallment(principal, annualRate, months);
        BigDecimal monthlyRate = BigDecimal.valueOf(annualRate).divide(BigDecimal.valueOf(1200), MathContext.DECIMAL64);
        BigDecimal balance = money(principal);
        List<Instalment> rows = new ArrayList<>(months);
        for (int month = 1; month <= months; month++) {
            BigDecimal interest = money(balance.multiply(monthlyRate));
            // The last instalment absorbs rounding so the balance closes at exactly zero.
            BigDecimal repaid = month == months ? balance : emi.subtract(interest).min(balance);
            balance = balance.subtract(repaid);
            rows.add(new Instalment(month, repaid.add(interest), repaid, interest, balance));
        }
        return rows;
    }

    public static BigDecimal totalPayable(BigDecimal principal, double annualRate, int months) {
        return schedule(principal, annualRate, months).stream()
            .map(Instalment::payment).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
