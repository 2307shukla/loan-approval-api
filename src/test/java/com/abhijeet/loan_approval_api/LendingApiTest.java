package com.abhijeet.loan_approval_api;

import com.abhijeet.loan_approval_api.service.CreditScoreService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.IntPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "jwt.secret=test-only-secret-not-used-anywhere-else-0123456789",
    "spring.datasource.url=jdbc:h2:mem:lending-api",
    "admin.username=officer",
    "admin.password=test-only-officer-password",
    "ratelimit.requests-per-minute=100000",
    "ratelimit.auth-requests-per-minute=100000"
})
@AutoConfigureMockMvc
class LendingApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static String credentials(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    private ResultActions auth(String path, String body) throws Exception {
        return mvc.perform(post("/api/auth/" + path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String login(String username, String password) throws Exception {
        return body(auth("login", credentials(username, password)).andExpect(status().isOk())).get("token").asText();
    }

    private String newUser() throws Exception {
        String name = unique("user");
        auth("register", credentials(name, "test-only-password")).andExpect(status().isOk());
        return login(name, "test-only-password");
    }

    private String officer() throws Exception {
        return login("officer", "test-only-officer-password");
    }

    private ResultActions as(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private ResultActions createCustomer(String token, String customerId) throws Exception {
        return as(token, post("/api/customer/create").param("customerId", customerId)
            .param("name", "Test Person").param("email", "person@example.com").param("phone", "5550100"));
    }

    private String customerScoring(String token, IntPredicate wanted) throws Exception {
        String id = unique("C");
        while (!wanted.test(CreditScoreService.scoreFor(id))) {
            id = unique("C");
        }
        createCustomer(token, id).andExpect(status().isOk());
        return id;
    }

    private ResultActions apply(String token, String customerId, String amount) throws Exception {
        return as(token, post("/api/loan/apply").param("customerId", customerId)
            .param("loanAmount", amount).param("purpose", "Home"));
    }

    @Test
    void usersOnlySeeTheirOwnRecords() throws Exception {
        String alice = newUser();
        String bob = newUser();
        String customer = customerScoring(alice, s -> true);
        long loanId = body(apply(alice, customer, "1000").andExpect(status().isOk())).get("id").asLong();
        long paymentId = body(as(alice, post("/api/payment/make").param("customerId", customer)
            .param("amount", "10").param("paymentType", "UPI")).andExpect(status().isOk())).get("id").asLong();
        long disputeId = body(as(alice, post("/api/dispute/raise").param("customerId", customer)
            .param("reason", "wrong charge")).andExpect(status().isOk())).get("id").asLong();

        for (String path : new String[] {"/api/customer/" + customer, "/api/loan/" + loanId,
                "/api/loan/" + loanId + "/schedule", "/api/payment/" + paymentId,
                "/api/payment/customer/" + customer, "/api/dispute/status/" + disputeId,
                "/api/credit/score?customerId=" + customer}) {
            as(bob, get(path)).andExpect(status().isNotFound());
        }
        for (String path : new String[] {"/api/customer/all", "/api/loan/all", "/api/payment/all", "/api/dispute/all"}) {
            as(bob, get(path)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            as(alice, get(path)).andExpect(jsonPath("$.length()").value(1));
        }
        apply(bob, customer, "1000").andExpect(status().isNotFound());
        as(bob, get("/api/loan/" + loanId)).andExpect(status().isNotFound());
        as(officer(), get("/api/loan/" + loanId)).andExpect(status().isOk());
    }

    @Test
    void onlyAnOfficerResolvesDisputes() throws Exception {
        String alice = newUser();
        String customer = customerScoring(alice, s -> true);
        long disputeId = body(as(alice, post("/api/dispute/raise").param("customerId", customer)
            .param("reason", "wrong charge"))).get("id").asLong();

        as(alice, put("/api/dispute/resolve/" + disputeId)).andExpect(status().isForbidden());
        String officer = officer();
        as(officer, put("/api/dispute/resolve/" + disputeId))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"));
        as(officer, put("/api/dispute/resolve/" + disputeId)).andExpect(status().isConflict());
    }

    @Test
    void largeLoansWaitForAnOfficerReview() throws Exception {
        String alice = newUser();
        String customer = customerScoring(alice, s -> s >= 600);
        JsonNode loan = body(apply(alice, customer, "2000000"));
        assertEquals("PENDING", loan.get("decision").asText());
        String review = "/api/loan/" + loan.get("id").asLong() + "/review";
        String schedule = "/api/loan/" + loan.get("id").asLong() + "/schedule";

        as(alice, get(schedule)).andExpect(status().isConflict());
        as(alice, put(review).param("decision", "APPROVED")).andExpect(status().isForbidden());
        String officer = officer();
        as(officer, put(review).param("decision", "MAYBE")).andExpect(status().isBadRequest());
        as(officer, put(review).param("decision", "APPROVED").param("comment", "Income verified"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decision").value("APPROVED"))
            .andExpect(jsonPath("$.reviewedBy").value("officer"))
            .andExpect(jsonPath("$.reviewedAt").isNotEmpty());
        as(officer, put(review).param("decision", "REJECTED")).andExpect(status().isConflict());
        as(alice, get(schedule)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(60));

        String history = "/api/loan/" + loan.get("id").asLong() + "/history";
        as(alice, get(history)).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].decision").value("PENDING"))
            .andExpect(jsonPath("$[0].actor").value(loan.get("appliedBy").asText()))
            .andExpect(jsonPath("$[1].decision").value("APPROVED"))
            .andExpect(jsonPath("$[1].actor").value("officer"))
            .andExpect(jsonPath("$[1].note").value("Income verified"));
        as(newUser(), get(history)).andExpect(status().isNotFound());
    }

    @Test
    void approvedLoanCarriesTermsAndSchedule() throws Exception {
        String alice = newUser();
        String customer = customerScoring(alice, s -> s >= 750);
        JsonNode loan = body(as(alice, post("/api/loan/apply").param("customerId", customer)
            .param("loanAmount", "100000").param("purpose", "Car").param("tenureMonths", "12")));
        assertEquals("APPROVED", loan.get("decision").asText());
        assertEquals(9.5, loan.get("interestRate").asDouble());
        assertEquals(12, loan.get("tenureMonths").asInt());
        assertEquals(8768.35, loan.get("monthlyInstallment").asDouble(), 0.001);
        assertEquals(CreditScoreService.scoreFor(customer), loan.get("creditScore").asInt());

        JsonNode rows = body(as(alice, get("/api/loan/" + loan.get("id").asLong() + "/schedule")));
        assertEquals(12, rows.size());
        assertEquals(0.0, rows.get(11).get("balance").asDouble(), 0.001);
    }

    @Test
    void badRequestsGetPreciseStatusCodes() throws Exception {
        String alice = newUser();
        String customer = customerScoring(alice, s -> true);

        createCustomer(alice, customer).andExpect(status().isConflict());
        apply(alice, "nobody", "1000").andExpect(status().isNotFound());
        for (String amount : new String[] {"0", "-5", "NaN", "Infinity", "abc", "1000000000"}) {
            apply(alice, customer, amount).andExpect(status().isBadRequest());
        }
        as(alice, post("/api/loan/apply").param("customerId", customer)).andExpect(status().isBadRequest());
        as(alice, post("/api/payment/make").param("customerId", customer)
            .param("amount", "NaN").param("paymentType", "UPI")).andExpect(status().isBadRequest());
        as(alice, get("/api/loan/abc")).andExpect(status().isBadRequest());
        as(alice, get("/api/nothing-here")).andExpect(status().isNotFound());
        as(alice, get("/api/loan/apply")).andExpect(status().is4xxClientError());
    }

    @Test
    void authenticationFailuresAreUnauthorized() throws Exception {
        String name = unique("user");
        auth("register", credentials(name, "test-only-password")).andExpect(status().isOk());
        auth("register", credentials(name, "test-only-password")).andExpect(status().isConflict());
        auth("register", credentials("officer", "test-only-password")).andExpect(status().isConflict());
        auth("register", credentials(unique("user"), "short")).andExpect(status().isBadRequest());
        auth("register", "{}").andExpect(status().isBadRequest());
        auth("register", "not json").andExpect(status().isBadRequest());
        auth("login", credentials(name, "wrong-password")).andExpect(status().isUnauthorized());
        as("garbage", get("/api/loan/all")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/loan/all")).andExpect(status().isUnauthorized());
        as("garbage", post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(credentials(name, "test-only-password"))).andExpect(status().isOk());
    }

    @Test
    void creditScoreIsStableAndInRange() throws Exception {
        String alice = newUser();
        String customer = customerScoring(alice, s -> true);
        JsonNode first = body(as(alice, get("/api/credit/score").param("customerId", customer)));
        JsonNode second = body(as(alice, get("/api/credit/score").param("customerId", customer)));
        assertEquals(first.get("id").asLong(), second.get("id").asLong());
        int score = CreditScoreService.scoreFor("polygenelubricants");
        assertEquals(true, score >= 300 && score <= 900);
    }

    private ResultActions repay(String token, String customerId, long loanId, String amount) throws Exception {
        return as(token, post("/api/payment/make").param("customerId", customerId)
            .param("amount", amount).param("paymentType", "UPI").param("loanId", Long.toString(loanId)));
    }

    @Test
    void repaymentsReduceTheLoanBalanceUntilItCloses() throws Exception {
        String alice = newUser();
        String customer = customerScoring(alice, s -> s >= 750);
        long loanId = body(as(alice, post("/api/loan/apply").param("customerId", customer)
            .param("loanAmount", "100000").param("purpose", "Car").param("tenureMonths", "12"))).get("id").asLong();
        String balance = "/api/loan/" + loanId + "/balance";

        JsonNode start = body(as(alice, get(balance)).andExpect(status().isOk()));
        assertEquals("ACTIVE", start.get("status").asText());
        assertEquals(0.0, start.get("paid").asDouble());
        BigDecimal total = new BigDecimal(start.get("totalPayable").asText());

        repay(alice, customer, loanId, "8768.35").andExpect(status().isOk())
            .andExpect(jsonPath("$.loanId").value(loanId));
        assertEquals(0, total.subtract(new BigDecimal("8768.35")).compareTo(
            new BigDecimal(body(as(alice, get(balance))).get("outstanding").asText())));

        repay(alice, customer, loanId, total.toPlainString()).andExpect(status().isConflict());
        repay(alice, customer, loanId, "10.001").andExpect(status().isBadRequest());
        repay(alice, customer, loanId, total.subtract(new BigDecimal("8768.35")).toPlainString())
            .andExpect(status().isOk());
        as(alice, get(balance)).andExpect(jsonPath("$.status").value("CLOSED"));
        repay(alice, customer, loanId, "1").andExpect(status().isConflict());
        as(alice, get("/api/payment/customer/" + customer)).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void repaymentsNeedAnApprovedLoanOfThatCustomer() throws Exception {
        String alice = newUser();
        String bob = newUser();
        String customer = customerScoring(alice, s -> s >= 600);
        String other = customerScoring(bob, s -> s >= 600);
        long pending = body(apply(alice, customer, "2000000")).get("id").asLong();

        repay(alice, customer, pending, "10").andExpect(status().isConflict());
        repay(bob, other, pending, "10").andExpect(status().isNotFound());
        repay(alice, customer, 999999, "10").andExpect(status().isNotFound());
        as(alice, get("/api/loan/" + pending + "/balance")).andExpect(status().isConflict());
        as(bob, get("/api/loan/" + pending + "/balance")).andExpect(status().isNotFound());
    }

    @Test
    void officerCanFilterTheReviewQueue() throws Exception {
        String alice = newUser();
        String customer = customerScoring(alice, s -> s >= 600);
        apply(alice, customer, "1000");
        apply(alice, customer, "2000000");

        as(alice, get("/api/loan/all")).andExpect(jsonPath("$.length()").value(2));
        as(alice, get("/api/loan/all").param("decision", "PENDING"))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].decision").value("PENDING"));
        as(alice, get("/api/loan/all").param("decision", "MAYBE")).andExpect(status().isBadRequest());
    }

    @Test
    void instalmentsMayNotExceedHalfTheMonthlyIncome() throws Exception {
        String alice = newUser();
        String customer = customerScoring(alice, s -> s >= 750);
        MockHttpServletRequestBuilder request = post("/api/loan/apply").param("customerId", customer)
            .param("loanAmount", "100000").param("purpose", "Car").param("tenureMonths", "12");
        // The instalment is 8768.35 a month.
        as(alice, request.param("monthlyIncome", "20000"))
            .andExpect(jsonPath("$.decision").value("APPROVED"));
        // The first loan's instalment now counts too: 17536.70 is more than half of 20000.
        as(alice, post("/api/loan/apply").param("customerId", customer).param("loanAmount", "100000")
                .param("purpose", "Car").param("tenureMonths", "12").param("monthlyIncome", "20000"))
            .andExpect(jsonPath("$.decision").value("REJECTED"))
            .andExpect(jsonPath("$.reason").value("Instalments would exceed 50% of monthly income"));
        as(alice, post("/api/loan/apply").param("customerId", customer).param("loanAmount", "1000")
                .param("purpose", "Car").param("monthlyIncome", "-1"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void loginTellsThePageWhetherThisIsAnOfficer() throws Exception {
        String name = unique("user");
        auth("register", credentials(name, "test-only-password")).andExpect(status().isOk());
        auth("login", credentials(name, "test-only-password")).andExpect(jsonPath("$.role").value("USER"));
        auth("login", credentials("officer", "test-only-officer-password"))
            .andExpect(jsonPath("$.role").value("ADMIN"));
    }
}
