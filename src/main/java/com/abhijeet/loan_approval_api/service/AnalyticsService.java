package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.LoanApplication;
import com.abhijeet.loan_approval_api.repository.CustomerDocumentRepository;
import com.abhijeet.loan_approval_api.repository.LoanRepository;
import com.abhijeet.loan_approval_api.repository.PaymentRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Portfolio figures for the officer dashboard. Cached briefly: they are read far more than they change. */
@Service
public class AnalyticsService {

    public record Analytics(long totalApplications, Map<String, Long> byDecision, double approvalRatePercent,
                            BigDecimal approvedAmount, BigDecimal repaidAmount, BigDecimal outstandingAmount,
                            double averageCreditScore, Map<String, Long> byRiskGrade, long fraudFlagged,
                            long documentsAwaitingReview, long paymentsCount, Map<String, Long> applicationsByMonth) {
    }

    private final LoanRepository loans;
    private final PaymentRepository payments;
    private final CustomerDocumentRepository documents;

    public AnalyticsService(LoanRepository loans, PaymentRepository payments, CustomerDocumentRepository documents) {
        this.loans = loans;
        this.payments = payments;
        this.documents = documents;
    }

    @Cacheable("analytics")
    public Analytics compute() {
        List<LoanApplication> all = loans.findAll();
        Map<String, Long> byDecision = new LinkedHashMap<>();
        for (String d : List.of(DecisionEngine.APPROVED, DecisionEngine.PENDING, DecisionEngine.REJECTED)) {
            byDecision.put(d, all.stream().filter(l -> d.equals(l.getDecision())).count());
        }
        long decided = byDecision.get(DecisionEngine.APPROVED) + byDecision.get(DecisionEngine.REJECTED);
        double rate = decided == 0 ? 0 : round(100.0 * byDecision.get(DecisionEngine.APPROVED) / decided);

        List<LoanApplication> approved = all.stream()
            .filter(l -> DecisionEngine.APPROVED.equals(l.getDecision())).toList();
        BigDecimal approvedAmount = sum(approved.stream().map(LoanApplication::getLoanAmount).toList());
        BigDecimal repaid = sum(approved.stream().map(LoanApplication::getAmountRepaid).toList());
        BigDecimal payable = sum(approved.stream()
            .filter(l -> l.getInterestRate() != null && l.getTenureMonths() != null)
            .map(l -> EmiCalculator.totalPayable(l.getLoanAmount(), l.getInterestRate(), l.getTenureMonths()))
            .toList());

        Map<String, Long> byRisk = new LinkedHashMap<>();
        for (String g : List.of(RiskEngine.LOW, RiskEngine.MEDIUM, RiskEngine.HIGH)) {
            byRisk.put(g, all.stream().filter(l -> g.equals(l.getRiskGrade())).count());
        }
        Map<String, Long> byMonth = new TreeMap<>();
        YearMonth now = YearMonth.now();
        for (int i = 5; i >= 0; i--) {
            byMonth.put(now.minusMonths(i).toString(), 0L);
        }
        all.stream().filter(l -> l.getCreatedAt() != null)
            .map(l -> YearMonth.from(l.getCreatedAt()).toString())
            .filter(byMonth::containsKey)
            .forEach(m -> byMonth.merge(m, 1L, Long::sum));

        return new Analytics(all.size(), byDecision, rate, approvedAmount, repaid, payable.subtract(repaid),
            round(all.stream().filter(l -> l.getCreditScore() != null)
                .mapToInt(LoanApplication::getCreditScore).average().orElse(0)),
            byRisk, all.stream().filter(l -> l.getFraudFlags() != null).count(),
            documents.countByStatus("PENDING") + documents.countByStatus("FLAGGED"),
            payments.count(), byMonth);
    }

    private static BigDecimal sum(List<BigDecimal> values) {
        return values.stream().filter(v -> v != null).reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
