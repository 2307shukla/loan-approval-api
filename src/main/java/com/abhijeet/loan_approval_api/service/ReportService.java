package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.LoanApplication;
import com.abhijeet.loan_approval_api.repository.LoanRepository;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Loan portfolio report as CSV, safe to open in Excel. */
@Service
public class ReportService {

    private final LoanRepository loans;

    public ReportService(LoanRepository loans) {
        this.loans = loans;
    }

    public String loansCsv() {
        StringBuilder out = new StringBuilder("id,customerId,amount,purpose,decision,reason,creditScore,"
            + "riskScore,riskGrade,fraudFlags,interestRate,tenureMonths,monthlyInstallment,amountRepaid,"
            + "appliedBy,reviewedBy,createdAt\n");
        List<LoanApplication> all = new java.util.ArrayList<>(loans.findAll());
        all.sort(Comparator.comparing(LoanApplication::getId));
        for (LoanApplication l : all) {
            out.append(Stream.of(l.getId(), l.getCustomerId(), l.getLoanAmount(), l.getPurpose(), l.getDecision(),
                    l.getReason(), l.getCreditScore(), l.getRiskScore(), l.getRiskGrade(), l.getFraudFlags(),
                    l.getInterestRate(), l.getTenureMonths(), l.getMonthlyInstallment(), l.getAmountRepaid(),
                    l.getAppliedBy(), l.getReviewedBy(), l.getCreatedAt())
                .map(ReportService::cell).collect(Collectors.joining(","))).append('\n');
        }
        return out.toString();
    }

    /** Quotes every cell and defuses spreadsheet formulas (CSV injection). */
    static String cell(Object value) {
        String text = Objects.toString(value, "");
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
