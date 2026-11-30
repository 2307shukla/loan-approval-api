package com.abhijeet.loan_approval_api.repository;

import com.abhijeet.loan_approval_api.entity.LoanEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LoanEventRepository extends JpaRepository<LoanEvent, Long> {
    List<LoanEvent> findByLoanIdOrderById(Long loanId);
}
