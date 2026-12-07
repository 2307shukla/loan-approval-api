package com.abhijeet.loan_approval_api.repository;

import com.abhijeet.loan_approval_api.entity.CustomerDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CustomerDocumentRepository extends JpaRepository<CustomerDocument, Long> {

    List<CustomerDocument> findByCustomerIdOrderById(String customerId);

    List<CustomerDocument> findByStatusOrderById(String status);

    long countByStatus(String status);

    boolean existsBySha256AndCustomerIdNot(String sha256, String customerId);

    /** Documents of this customer whose exact file was also uploaded for a different customer. */
    @Query("select count(d) from CustomerDocument d where d.customerId = :customerId and exists "
        + "(select 1 from CustomerDocument o where o.sha256 = d.sha256 and o.customerId <> d.customerId)")
    long countSharedDocuments(@Param("customerId") String customerId);
}
