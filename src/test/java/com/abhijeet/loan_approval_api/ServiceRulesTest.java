package com.abhijeet.loan_approval_api;

import com.abhijeet.loan_approval_api.entity.CreditScore;
import com.abhijeet.loan_approval_api.entity.Customer;
import com.abhijeet.loan_approval_api.repository.CreditScoreRepository;
import com.abhijeet.loan_approval_api.repository.CustomerRepository;
import com.abhijeet.loan_approval_api.service.AccessService;
import com.abhijeet.loan_approval_api.service.CreditScoreService;
import com.abhijeet.loan_approval_api.service.CustomerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.util.function.IntPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ServiceRulesTest {

    @Mock
    private CreditScoreRepository scores;
    @Mock
    private CustomerRepository customers;
    @Mock
    private AccessService access;

    @InjectMocks
    private CreditScoreService creditScores;
    @InjectMocks
    private CustomerService customerService;

    private static String idScoring(IntPredicate wanted) {
        int n = 0;
        while (!wanted.test(CreditScoreService.scoreFor("ID" + n))) {
            n++;
        }
        return "ID" + n;
    }

    @ParameterizedTest
    @CsvSource({"750, 900, EXCELLENT", "600, 749, GOOD", "450, 599, AVERAGE", "300, 449, POOR"})
    void ratingFollowsTheScoreBand(int low, int high, String rating) {
        when(access.isOfficer()).thenReturn(true);
        when(scores.save(any())).thenAnswer(call -> call.getArgument(0));

        CreditScore result = creditScores.getCreditScore(idScoring(s -> s >= low && s <= high));

        assertEquals(rating, result.getRating());
    }

    @Test
    void aStoredScoreIsReusedAndAStaleOneReplaced() {
        when(access.isOfficer()).thenReturn(true);
        CreditScore stored = new CreditScore();
        stored.setScore(CreditScoreService.scoreFor("A001"));
        when(scores.findFirstByCustomerIdOrderByIdDesc("A001")).thenReturn(stored);

        assertEquals(stored, creditScores.getCreditScore("A001"));
        verify(scores, never()).save(any());

        stored.setScore(1);
        when(scores.save(any())).thenAnswer(call -> call.getArgument(0));
        assertEquals(CreditScoreService.scoreFor("A001"), creditScores.getCreditScore("A001").getScore());
    }

    @Test
    void anOrdinaryUserCanOnlyScoreTheirOwnCustomer() {
        when(access.requireCustomer("A001")).thenThrow(AccessService.notFound("Customer not found"));

        assertThrows(ResponseStatusException.class, () -> creditScores.getCreditScore("A001"));
        verifyNoInteractions(scores);
    }

    @ParameterizedTest
    @CsvSource({"' ', Name, a@b.co", "C1, ' ', a@b.co", "C1, Name, not-an-email", "C1, Name, @b.co",
        "C1, Name, a@"})
    void badCustomerDetailsAreRejectedBeforeSaving(String id, String name, String email) {
        assertThrows(IllegalArgumentException.class,
            () -> customerService.createCustomer(id, name, email, "5550100"));
        verifyNoInteractions(customers);
    }

    @Test
    void aCustomerIdCanOnlyBeUsedOnce() {
        when(customers.findByCustomerId("C1")).thenReturn(new Customer());

        assertThrows(ResponseStatusException.class,
            () -> customerService.createCustomer("C1", "Name", "a@b.co", "5550100"));
        verify(customers, never()).save(any());
    }
}
