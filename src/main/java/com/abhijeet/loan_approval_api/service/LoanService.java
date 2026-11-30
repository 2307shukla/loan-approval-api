package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.LoanApplication;
import com.abhijeet.loan_approval_api.entity.LoanEvent;
import com.abhijeet.loan_approval_api.repository.LoanEventRepository;
import com.abhijeet.loan_approval_api.repository.LoanRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class LoanService {

    private static final Logger logger = LoggerFactory.getLogger(LoanService.class);

    private final LoanRepository loans;
    private final LoanEventRepository events;
    private final AccessService access;

    public LoanService(LoanRepository loans, LoanEventRepository events, AccessService access) {
        this.loans = loans;
        this.events = events;
        this.access = access;
    }

    @Transactional
    public LoanApplication applyLoan(String customerId, Double loanAmount, String purpose, int tenureMonths) {
        Amounts.requireText(customerId, "Customer ID");
        Amounts.require(loanAmount, "Loan amount");
        Amounts.requireText(purpose, "Purpose");
        if (tenureMonths < 6 || tenureMonths > 360) {
            throw new IllegalArgumentException("Tenure must be between 6 and 360 months");
        }
        access.requireCustomer(customerId);

        int score = CreditScoreService.scoreFor(customerId);
        DecisionEngine.Decision decision = DecisionEngine.decide(score, loanAmount);
        LoanApplication app = new LoanApplication();
        app.setCustomerId(customerId);
        app.setLoanAmount(loanAmount);
        app.setPurpose(purpose);
        app.setCreditScore(score);
        app.setTenureMonths(tenureMonths);
        app.setDecision(decision.decision());
        app.setReason(decision.reason());
        app.setAppliedBy(access.username());
        if (!DecisionEngine.REJECTED.equals(decision.decision())) {
            double rate = DecisionEngine.annualRate(score);
            app.setInterestRate(rate);
            app.setMonthlyInstallment(EmiCalculator.monthlyInstallment(loanAmount, rate, tenureMonths));
        }
        LoanApplication saved = loans.save(app);
        events.save(new LoanEvent(saved.getId(), decision.decision(), access.username(), decision.reason()));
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
        logger.info("Loan {} reviewed: {}", id, decision);
        return find(id);
    }

    public List<LoanApplication> getAllLoans() {
        return access.visible(loans::findAll, loans::findByCustomerIdIn);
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

    public List<LoanEvent> getHistory(Long id) {
        getLoanById(id);
        return events.findByLoanIdOrderById(id);
    }

    private LoanApplication find(Long id) {
        return loans.findById(id).orElseThrow(() -> AccessService.notFound("Loan not found with ID: " + id));
    }
}
