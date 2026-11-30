package com.abhijeet.loan_approval_api;

import com.abhijeet.loan_approval_api.service.DecisionEngine;
import com.abhijeet.loan_approval_api.service.EmiCalculator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoanServiceTest {

    @ParameterizedTest
    @CsvSource({
        "700, 1000000, APPROVED",
        "700, 1000001, PENDING",
        "699,  500000, APPROVED",
        "699,  500001, PENDING",
        "600,  500000, APPROVED",
        "599,       1, REJECTED",
        "900, 5000000, PENDING"
    })
    void decisionFollowsTheDocumentedTable(int score, double amount, String expected) {
        assertEquals(expected, DecisionEngine.decide(score, amount).decision());
    }

    @Test
    void rateDependsOnScore() {
        assertEquals(9.5, DecisionEngine.annualRate(750));
        assertEquals(10.5, DecisionEngine.annualRate(700));
        assertEquals(12.0, DecisionEngine.annualRate(699));
    }

    @Test
    void emiMatchesTheStandardFormula() {
        assertEquals(8884.88, EmiCalculator.monthlyInstallment(100_000, 12.0, 12), 0.001);
    }

    @Test
    void scheduleRepaysThePrincipalExactly() {
        var rows = EmiCalculator.schedule(100_000, 12.0, 12);
        double principal = rows.stream().mapToDouble(r -> r.principal()).sum();
        assertEquals(100_000, principal, 0.001);
        assertEquals(1000.00, rows.get(0).interest(), 0.001);
        assertEquals(0, rows.get(11).balance(), 0.001);
    }

    @Test
    void neighbouringCustomerIdsGetDifferentScores() {
        var scores = java.util.stream.IntStream.rangeClosed(1001, 1020)
            .map(i -> com.abhijeet.loan_approval_api.service.CreditScoreService.scoreFor("C" + i))
            .summaryStatistics();
        org.junit.jupiter.api.Assertions.assertTrue(scores.getMax() - scores.getMin() > 200);
    }
}
