package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.CreditScore;
import com.abhijeet.loan_approval_api.repository.CreditScoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

@Service
public class CreditScoreService {

    private static final Logger logger = LoggerFactory.getLogger(CreditScoreService.class);

    private final CreditScoreRepository repository;
    private final AccessService access;

    public CreditScoreService(CreditScoreRepository repository, AccessService access) {
        this.repository = repository;
        this.access = access;
    }

    /** Simulated bureau score in the usual 300-900 range, stable for a customer ID. */
    public static int scoreFor(String customerId) {
        CRC32 crc = new CRC32();
        crc.update(customerId.getBytes(StandardCharsets.UTF_8));
        return 300 + (int) (crc.getValue() % 601);
    }

    public CreditScore getCreditScore(String customerId) {
        Amounts.requireText(customerId, "Customer ID");
        // Officers (and the Pega integration account) may score an applicant who is not registered yet.
        if (!access.isOfficer()) {
            access.requireCustomer(customerId);
        }
        int score = scoreFor(customerId);
        CreditScore latest = repository.findFirstByCustomerIdOrderByIdDesc(customerId);
        if (latest != null && latest.getScore() == score) {
            return latest;
        }
        CreditScore creditScore = new CreditScore();
        creditScore.setCustomerId(customerId);
        creditScore.setScore(score);
        creditScore.setRating(rating(score));
        logger.info("Credit score calculated for customerId: {}", customerId);
        return repository.save(creditScore);
    }

    private static String rating(int score) {
        if (score >= 750) {
            return "EXCELLENT";
        }
        if (score >= 600) {
            return "GOOD";
        }
        return score >= 450 ? "AVERAGE" : "POOR";
    }
}
