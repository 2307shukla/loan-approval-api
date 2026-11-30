package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.Dispute;
import com.abhijeet.loan_approval_api.repository.DisputeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DisputeService {

    private static final Logger logger = LoggerFactory.getLogger(DisputeService.class);

    private final DisputeRepository disputes;
    private final AccessService access;

    public DisputeService(DisputeRepository disputes, AccessService access) {
        this.disputes = disputes;
        this.access = access;
    }

    public Dispute raiseDispute(String customerId, String reason) {
        Amounts.requireText(customerId, "Customer ID");
        Amounts.requireText(reason, "Reason");
        access.requireCustomer(customerId);
        Dispute dispute = new Dispute();
        dispute.setCustomerId(customerId);
        dispute.setReason(reason);
        dispute.setStatus("OPEN");
        logger.info("Dispute raised for customerId: {}", customerId);
        return disputes.save(dispute);
    }

    public Dispute resolveDispute(Long id) {
        Dispute dispute = find(id);
        if ("RESOLVED".equals(dispute.getStatus())) {
            throw AccessService.conflict("Dispute is already resolved");
        }
        dispute.setStatus("RESOLVED");
        logger.info("Dispute resolved with ID: {}", id);
        return disputes.save(dispute);
    }

    public Dispute getDisputeStatus(Long id) {
        return access.requireVisible(find(id), Dispute::getCustomerId, "Dispute");
    }

    public List<Dispute> getAllDisputes() {
        return access.visible(disputes::findAll, disputes::findByCustomerIdIn);
    }

    private Dispute find(Long id) {
        return disputes.findById(id)
            .orElseThrow(() -> AccessService.notFound("Dispute not found with ID: " + id));
    }
}
