package com.abhijeet.loan_approval_api.repository;

import com.abhijeet.loan_approval_api.entity.LoanApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface LoanRepository extends JpaRepository<LoanApplication, Long> {

    List<LoanApplication> findByCustomerIdIn(List<String> customerIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update LoanApplication l set l.decision = :decision, l.reason = :reason, "
        + "l.reviewedBy = :reviewer, l.reviewedAt = :at where l.id = :id and l.decision = 'PENDING'")
    int review(@Param("id") Long id, @Param("decision") String decision, @Param("reason") String reason,
               @Param("reviewer") String reviewer, @Param("at") LocalDateTime at);
}
