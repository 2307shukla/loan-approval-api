package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.Payment;
import com.abhijeet.loan_approval_api.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PaymentService {

    private static final Logger logger = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final AccessService access;

    public PaymentService(PaymentRepository payments, AccessService access) {
        this.payments = payments;
        this.access = access;
    }

    public Payment makePayment(String customerId, Double amount, String paymentType) {
        Amounts.requireText(customerId, "Customer ID");
        Amounts.require(amount, "Payment amount");
        Amounts.requireText(paymentType, "Payment type");
        access.requireCustomer(customerId);
        Payment payment = new Payment();
        payment.setCustomerId(customerId);
        payment.setAmount(amount);
        payment.setPaymentType(paymentType);
        payment.setStatus("SUCCESS");
        logger.info("Payment recorded for customerId: {}", customerId);
        return payments.save(payment);
    }

    public List<Payment> getPaymentsByCustomer(String customerId) {
        access.requireCustomer(customerId);
        return payments.findByCustomerId(customerId);
    }

    public List<Payment> getAllPayments() {
        return access.visible(payments::findAll, payments::findByCustomerIdIn);
    }

    public Payment getPaymentById(Long id) {
        Payment payment = payments.findById(id)
            .orElseThrow(() -> AccessService.notFound("Payment not found with ID: " + id));
        return access.requireVisible(payment, Payment::getCustomerId, "Payment");
    }
}
