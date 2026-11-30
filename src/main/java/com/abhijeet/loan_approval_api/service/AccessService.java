package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.Customer;
import com.abhijeet.loan_approval_api.repository.CustomerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** Officers see everything; other users only the customers they created and their records. */
@Service
public class AccessService {

    private final CustomerRepository customers;

    public AccessService(CustomerRepository customers) {
        this.customers = customers;
    }

    public String username() {
        return authentication().getName();
    }

    public boolean isOfficer() {
        return authentication().getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    public Customer requireCustomer(String customerId) {
        Customer customer = customers.findByCustomerId(customerId);
        if (customer == null || !(isOfficer() || username().equals(customer.getOwner()))) {
            throw notFound("Customer not found with ID: " + customerId);
        }
        return customer;
    }

    /** Another user's record is reported as missing, so IDs cannot be probed. */
    public <T> T requireVisible(T record, Function<T, String> customerId, String what) {
        if (!isOfficer() && !ownCustomerIds().contains(customerId.apply(record))) {
            throw notFound(what + " not found");
        }
        return record;
    }

    public <T> List<T> visible(Supplier<List<T>> all, Function<List<String>, List<T>> byCustomerIds) {
        return isOfficer() ? all.get() : byCustomerIds.apply(ownCustomerIds());
    }

    public List<String> ownCustomerIds() {
        return customers.findByOwner(username()).stream().map(Customer::getCustomerId).toList();
    }

    public static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    public static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private Authentication authentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
