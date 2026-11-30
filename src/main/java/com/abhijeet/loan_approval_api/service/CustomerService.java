package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.Customer;
import com.abhijeet.loan_approval_api.repository.CustomerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CustomerService {

    private static final Logger logger = LoggerFactory.getLogger(CustomerService.class);

    private final CustomerRepository customers;
    private final AccessService access;

    public CustomerService(CustomerRepository customers, AccessService access) {
        this.customers = customers;
        this.access = access;
    }

    public Customer createCustomer(String customerId, String name, String email, String phone) {
        Amounts.requireText(customerId, "Customer ID");
        Amounts.requireText(name, "Name");
        Amounts.requireText(email, "Email");
        Amounts.requireText(phone, "Phone");
        if (email.indexOf('@') < 1 || email.endsWith("@")) {
            throw new IllegalArgumentException("Email is not valid");
        }
        if (customers.findByCustomerId(customerId) != null) {
            throw AccessService.conflict("Customer ID is already in use");
        }
        Customer customer = new Customer();
        customer.setCustomerId(customerId);
        customer.setName(name);
        customer.setEmail(email);
        customer.setPhone(phone);
        customer.setOwner(access.username());
        logger.info("Creating customer with customerId: {}", customerId);
        return customers.save(customer);
    }

    public Customer getCustomer(String customerId) {
        return access.requireCustomer(customerId);
    }

    public List<Customer> getAllCustomers() {
        return access.isOfficer() ? customers.findAll() : customers.findByOwner(access.username());
    }
}
