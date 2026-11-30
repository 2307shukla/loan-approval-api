package com.abhijeet.loan_approval_api.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public final class EmiCalculator {

    public record Instalment(int month, double payment, double principal, double interest, double balance) {
    }

    private EmiCalculator() {
    }

    public static double monthlyInstallment(double principal, double annualRate, int months) {
        double r = annualRate / 1200;
        return money(principal * r / (1 - Math.pow(1 + r, -months))).doubleValue();
    }

    public static List<Instalment> schedule(double principal, double annualRate, int months) {
        BigDecimal emi = money(monthlyInstallment(principal, annualRate, months));
        BigDecimal balance = money(principal);
        List<Instalment> rows = new ArrayList<>(months);
        for (int month = 1; month <= months; month++) {
            BigDecimal interest = money(balance.doubleValue() * annualRate / 1200);
            // The last instalment absorbs rounding so the balance closes at exactly zero.
            BigDecimal repaid = month == months ? balance : emi.subtract(interest).min(balance);
            balance = balance.subtract(repaid);
            rows.add(new Instalment(month, repaid.add(interest).doubleValue(), repaid.doubleValue(),
                interest.doubleValue(), balance.doubleValue()));
        }
        return rows;
    }

    private static BigDecimal money(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}
