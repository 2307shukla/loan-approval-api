package com.abhijeet.loan_approval_api;

import com.abhijeet.loan_approval_api.service.DecisionEngine;
import com.abhijeet.loan_approval_api.service.EmiCalculator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoanServiceTest {

    private static final BigDecimal HUNDRED_THOUSAND = new BigDecimal("100000");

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
        assertEquals(expected, DecisionEngine.decide(score, BigDecimal.valueOf(amount)).decision());
    }

    @Test
    void rateDependsOnScore() {
        assertEquals(9.5, DecisionEngine.annualRate(750));
        assertEquals(10.5, DecisionEngine.annualRate(700));
        assertEquals(12.0, DecisionEngine.annualRate(699));
    }

    @Test
    void emiMatchesTheStandardFormula() {
        assertEquals(new BigDecimal("8884.88"), EmiCalculator.monthlyInstallment(HUNDRED_THOUSAND, 12.0, 12));
    }

    @Test
    void scheduleRepaysThePrincipalExactly() {
        var rows = EmiCalculator.schedule(HUNDRED_THOUSAND, 12.0, 12);
        BigDecimal principal = rows.stream().map(r -> r.principal()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, principal.compareTo(HUNDRED_THOUSAND));
        assertEquals(new BigDecimal("1000.00"), rows.get(0).interest());
        assertEquals(0, rows.get(11).balance().signum());
    }

    @Test
    void neighbouringCustomerIdsGetDifferentScores() {
        var scores = java.util.stream.IntStream.rangeClosed(1001, 1020)
            .map(i -> com.abhijeet.loan_approval_api.service.CreditScoreService.scoreFor("C" + i))
            .summaryStatistics();
        org.junit.jupiter.api.Assertions.assertTrue(scores.getMax() - scores.getMin() > 200);
    }
}
