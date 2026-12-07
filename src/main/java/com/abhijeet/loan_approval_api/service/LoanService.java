package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.LoanApplication;
import com.abhijeet.loan_approval_api.entity.LoanEvent;
import com.abhijeet.loan_approval_api.repository.LoanEventRepository;
import com.abhijeet.loan_approval_api.repository.LoanRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class LoanService {

    public record Balance(BigDecimal totalPayable, BigDecimal paid, BigDecimal outstanding, String status) {
    }

    private static final Logger logger = LoggerFactory.getLogger(LoanService.class);

    private final LoanRepository loans;
    private final LoanEventRepository events;
    private final AccessService access;
    private final FraudDetector fraud;
    private final NotificationService notifications;

    public LoanService(LoanRepository loans, LoanEventRepository events, AccessService access,
                       FraudDetector fraud, NotificationService notifications) {
        this.loans = loans;
        this.events = events;
        this.access = access;
        this.fraud = fraud;
        this.notifications = notifications;
    }

    @Transactional
    public LoanApplication applyLoan(String customerId, BigDecimal loanAmount, String purpose, int tenureMonths,
                                     BigDecimal monthlyIncome) {
        Amounts.requireText(customerId, "Customer ID");
        Amounts.require(loanAmount, "Loan amount");
        Amounts.requireText(purpose, "Purpose");
        if (tenureMonths < 6 || tenureMonths > 360) {
            throw new IllegalArgumentException("Tenure must be between 6 and 360 months");
        }
        if (monthlyIncome != null) {
            Amounts.require(monthlyIncome, "Monthly income");
        }
        access.requireCustomer(customerId);

        int score = CreditScoreService.scoreFor(customerId);
        List<String> flags = fraud.check(customerId, loanAmount, monthlyIncome);
        DecisionEngine.Decision decision = DecisionEngine.decide(score, loanAmount);
        BigDecimal instalments = openInstalments(customerId).add(EmiCalculator.monthlyInstallment(
            loanAmount, DecisionEngine.annualRate(score), tenureMonths));
        if (monthlyIncome != null && !DecisionEngine.REJECTED.equals(decision.decision())
                && !DecisionEngine.affordable(instalments, monthlyIncome)) {
            decision = new DecisionEngine.Decision(DecisionEngine.REJECTED,
                "Instalments would exceed 50% of monthly income");
        }
        // A fraud signal never auto-approves: the loan waits for an officer.
        if (!flags.isEmpty() && DecisionEngine.APPROVED.equals(decision.decision())) {
            decision = new DecisionEngine.Decision(DecisionEngine.PENDING,
                "Held for fraud review: " + flags.size() + " signal(s)");
        }
        RiskEngine.Risk risk = RiskEngine.assess(score, loanAmount, tenureMonths,
            monthlyIncome == null ? null : instalments, monthlyIncome);
        LoanApplication app = new LoanApplication();
        app.setCustomerId(customerId);
        app.setLoanAmount(loanAmount);
        app.setPurpose(purpose);
        app.setCreditScore(score);
        app.setTenureMonths(tenureMonths);
        app.setDecision(decision.decision());
        app.setReason(decision.reason());
        app.setAppliedBy(access.username());
        app.setRiskScore(risk.score());
        app.setRiskGrade(risk.grade());
        app.setFraudFlags(flags.isEmpty() ? null : String.join("; ", flags));
        if (!DecisionEngine.REJECTED.equals(decision.decision())) {
            double rate = DecisionEngine.annualRate(score);
            app.setInterestRate(rate);
            app.setMonthlyInstallment(EmiCalculator.monthlyInstallment(loanAmount, rate, tenureMonths));
        }
        LoanApplication saved = loans.save(app);
        events.save(new LoanEvent(saved.getId(), decision.decision(), access.username(), decision.reason()));
        notifications.notify(access.username(), "Loan " + saved.getId() + " " + decision.decision(),
            decision.reason());
        logger.info("Loan {} {} for customerId: {}", saved.getId(), decision.decision(), customerId);
        return saved;
    }

    @Transactional
    public LoanApplication review(Long id, String decision, String comment) {
        if (!DecisionEngine.APPROVED.equals(decision) && !DecisionEngine.REJECTED.equals(decision)) {
            throw new IllegalArgumentException("Decision must be APPROVED or REJECTED");
        }
        if (comment != null && comment.length() > 255) {
            throw new IllegalArgumentException("Comment must be at most 255 characters");
        }
        find(id);
        String note = comment == null || comment.isBlank() ? "Reviewed by officer" : comment;
        // Conditional update: of two concurrent reviews only one can win.
        if (loans.review(id, decision, note, access.username(), LocalDateTime.now()) == 0) {
            throw AccessService.conflict("Only a PENDING loan can be reviewed");
        }
        events.save(new LoanEvent(id, decision, access.username(), note));
        LoanApplication reviewed = find(id);
        notifications.notify(reviewed.getAppliedBy(), "Loan " + id + " " + decision, note);
        logger.info("Loan {} reviewed: {}", id, decision);
        return reviewed;
    }

    public List<LoanApplication> getAllLoans(String decision) {
        if (decision != null && !List.of(DecisionEngine.APPROVED, DecisionEngine.PENDING,
                DecisionEngine.REJECTED).contains(decision)) {
            throw new IllegalArgumentException("Decision must be APPROVED, PENDING or REJECTED");
        }
        List<LoanApplication> visible = access.visible(loans::findAll, loans::findByCustomerIdIn);
        return decision == null ? visible
            : visible.stream().filter(loan -> decision.equals(loan.getDecision())).toList();
    }

    /** Monthly instalments of the customer's approved loans that are not yet repaid. */
    private BigDecimal openInstalments(String customerId) {
        return loans.findByCustomerIdIn(List.of(customerId)).stream()
            .filter(loan -> DecisionEngine.APPROVED.equals(loan.getDecision())
                && loan.getInterestRate() != null && loan.getMonthlyInstallment() != null)
            .filter(loan -> loan.getAmountRepaid() == null
                || loan.getAmountRepaid().compareTo(totalPayable(loan)) < 0)
            .map(LoanApplication::getMonthlyInstallment)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public LoanApplication getLoanById(Long id) {
        return access.requireVisible(find(id), LoanApplication::getCustomerId, "Loan");
    }

    public List<EmiCalculator.Instalment> getSchedule(Long id) {
        LoanApplication loan = getLoanById(id);
        if (!DecisionEngine.APPROVED.equals(loan.getDecision())
                || loan.getInterestRate() == null || loan.getTenureMonths() == null) {
            throw AccessService.conflict("A repayment schedule exists only for approved loans with terms");
        }
        return EmiCalculator.schedule(loan.getLoanAmount(), loan.getInterestRate(), loan.getTenureMonths());
    }

    public Balance getBalance(Long id) {
        LoanApplication loan = getLoanById(id);
        BigDecimal total = totalPayable(loan);
        BigDecimal paid = loan.getAmountRepaid() == null ? BigDecimal.ZERO : loan.getAmountRepaid();
        BigDecimal outstanding = total.subtract(paid);
        return new Balance(total, paid, outstanding, outstanding.signum() == 0 ? "CLOSED" : "ACTIVE");
    }

    /** Applies a payment to an approved loan of this customer. */
    @Transactional
    public void repay(Long id, String customerId, BigDecimal amount) {
        LoanApplication loan = getLoanById(id);
        if (!loan.getCustomerId().equals(customerId)) {
            throw AccessService.notFound("Loan not found with ID: " + id);
        }
        if (loans.repay(id, amount, totalPayable(loan)) == 0) {
            throw AccessService.conflict("Payment is more than the outstanding balance");
        }
    }

    private BigDecimal totalPayable(LoanApplication loan) {
        if (!DecisionEngine.APPROVED.equals(loan.getDecision())
                || loan.getInterestRate() == null || loan.getTenureMonths() == null) {
            throw AccessService.conflict("Only approved loans with terms have a balance");
        }
        return EmiCalculator.totalPayable(loan.getLoanAmount(), loan.getInterestRate(), loan.getTenureMonths());
    }

    public List<LoanEvent> getHistory(Long id) {
        getLoanById(id);
        return events.findByLoanIdOrderById(id);
    }

    private LoanApplication find(Long id) {
        return loans.findById(id).orElseThrow(() -> AccessService.notFound("Loan not found with ID: " + id));
    }
}
