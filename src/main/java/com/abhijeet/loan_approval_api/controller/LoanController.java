package com.abhijeet.loan_approval_api.controller;

import com.abhijeet.loan_approval_api.entity.LoanApplication;
import com.abhijeet.loan_approval_api.entity.LoanEvent;
import com.abhijeet.loan_approval_api.service.EligibilityService;
import com.abhijeet.loan_approval_api.service.EmiCalculator;
import com.abhijeet.loan_approval_api.service.RiskEngine;
import com.abhijeet.loan_approval_api.service.LoanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/loan")
@Tag(name = "Loan Controller", description = "APIs for Loan Application Management")
@Validated
public class LoanController {

    @Autowired
    private LoanService loanService;

    @Autowired
    private EligibilityService eligibilityService;

    @Operation(summary = "Check loan eligibility",
               description = "Maximum amount, rate and instalment this customer could get, without applying")
    @GetMapping("/eligibility")
    public EligibilityService.Eligibility eligibility(@RequestParam String customerId,
            @RequestParam BigDecimal monthlyIncome,
            @RequestParam(defaultValue = "60") int tenureMonths) {
        return eligibilityService.check(customerId, monthlyIncome, tenureMonths);
    }

    @Operation(summary = "Preview risk assessment",
               description = "Risk score 0-100, grade and the factors behind it, without applying")
    @GetMapping("/risk-preview")
    public RiskEngine.Risk riskPreview(@RequestParam String customerId, @RequestParam BigDecimal loanAmount,
            @RequestParam(defaultValue = "60") int tenureMonths,
            @RequestParam(required = false) BigDecimal monthlyIncome) {
        return eligibilityService.riskPreview(customerId, loanAmount, tenureMonths, monthlyIncome);
    }

    @Operation(summary = "Apply for a loan",
               description = "Submit a loan application - returns APPROVED, PENDING or REJECTED")
    @PostMapping("/apply")
    public LoanApplication applyLoan(
            @RequestParam
            @NotBlank(message = "Customer ID is required")
            String customerId,
            @RequestParam
            BigDecimal loanAmount,
            @RequestParam
            @NotBlank(message = "Purpose is required")
            String purpose,
            @RequestParam(defaultValue = "60")
            int tenureMonths,
            @RequestParam(required = false)
            BigDecimal monthlyIncome) {
        return loanService.applyLoan(customerId, loanAmount, purpose, tenureMonths, monthlyIncome);
    }

    @Operation(summary = "Get all loan applications",
               description = "Loans you may see; decision=PENDING gives the officer's review queue")
    @GetMapping("/all")
    public List<LoanApplication> getAllLoans(@RequestParam(required = false) String decision) {
        return loanService.getAllLoans(decision);
    }

    @Operation(summary = "Get loan by ID",
               description = "Returns a single loan application by ID")
    @GetMapping("/{id}")
    public LoanApplication getLoanById(@PathVariable Long id) {
        return loanService.getLoanById(id);
    }

    @Operation(summary = "Review a pending loan",
               description = "Officer only - decision is APPROVED or REJECTED")
    @PutMapping("/{id}/review")
    public LoanApplication reviewLoan(@PathVariable Long id,
            @RequestParam String decision,
            @RequestParam(required = false) String comment) {
        return loanService.review(id, decision, comment);
    }

    @Operation(summary = "Get repayment schedule",
               description = "Month by month principal and interest for an approved loan")
    @GetMapping("/{id}/schedule")
    public List<EmiCalculator.Instalment> getSchedule(@PathVariable Long id) {
        return loanService.getSchedule(id);
    }

    @Operation(summary = "Get loan balance",
               description = "Total payable, paid and outstanding for an approved loan")
    @GetMapping("/{id}/balance")
    public LoanService.Balance getBalance(@PathVariable Long id) {
        return loanService.getBalance(id);
    }

    @Operation(summary = "Get decision history",
               description = "Audit trail of every decision on a loan")
    @GetMapping("/{id}/history")
    public List<LoanEvent> getHistory(@PathVariable Long id) {
        return loanService.getHistory(id);
    }
}
