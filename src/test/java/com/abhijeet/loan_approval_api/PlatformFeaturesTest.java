package com.abhijeet.loan_approval_api;

import com.abhijeet.loan_approval_api.service.CreditScoreService;
import com.abhijeet.loan_approval_api.service.RiskEngine;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.IntPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "jwt.secret=test-only-secret-not-used-anywhere-else-0123456789",
    "spring.datasource.url=jdbc:h2:mem:platform-features",
    "admin.username=officer",
    "admin.password=test-only-officer-password",
    "ratelimit.requests-per-minute=100000",
    "ratelimit.auth-requests-per-minute=100000"
})
@AutoConfigureMockMvc
class PlatformFeaturesTest {

    private static final byte[] PDF = "%PDF-1.4 test document".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String login(String user, String password) throws Exception {
        String creds = "{\"username\":\"" + user + "\",\"password\":\"" + password + "\"}";
        return body(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(creds))
            .andExpect(status().isOk())).get("token").asText();
    }

    private String newUser() throws Exception {
        String name = unique("user");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"" + name + "\",\"password\":\"test-only-password\"}")).andExpect(status().isOk());
        return login(name, "test-only-password");
    }

    private String officer() throws Exception {
        return login("officer", "test-only-officer-password");
    }

    private ResultActions as(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private String customer(String token, IntPredicate wanted) throws Exception {
        String id = unique("C");
        while (!wanted.test(CreditScoreService.scoreFor(id))) {
            id = unique("C");
        }
        as(token, post("/api/customer/create").param("customerId", id).param("name", "Test Person")
            .param("email", "person@example.com").param("phone", "5550100")).andExpect(status().isOk());
        return id;
    }

    private ResultActions apply(String token, String customer, String amount, String income) throws Exception {
        MockHttpServletRequestBuilder req = post("/api/loan/apply").param("customerId", customer)
            .param("loanAmount", amount).param("purpose", "Home").param("tenureMonths", "60");
        if (income != null) {
            req.param("monthlyIncome", income);
        }
        return as(token, req);
    }

    private ResultActions upload(String token, String customer, byte[] content, String name) throws Exception {
        return as(token, multipart("/api/documents/upload")
            .file(new MockMultipartFile("file", name, "application/pdf", content))
            .param("customerId", customer).param("docType", "ID_PROOF"));
    }

    @Test
    void riskEngineGradesAndExplains() {
        RiskEngine.Risk safe = RiskEngine.assess(850, new BigDecimal("100000"), 60,
            new BigDecimal("2000"), new BigDecimal("100000"));
        assertEquals(RiskEngine.LOW, safe.grade());
        RiskEngine.Risk risky = RiskEngine.assess(610, new BigDecimal("900000"), 300,
            new BigDecimal("20000"), new BigDecimal("40000"));
        assertEquals(RiskEngine.HIGH, risky.grade());
        assertTrue(risky.factors().size() >= 3);
    }

    @Test
    void eligibilityAndRiskPreviewDoNotCreateLoans() throws Exception {
        String alice = newUser();
        String good = customer(alice, s -> s >= 750);
        as(alice, get("/api/loan/eligibility").param("customerId", good).param("monthlyIncome", "100000"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.eligible").value(true))
            .andExpect(jsonPath("$.interestRate").value(9.5))
            .andExpect(jsonPath("$.maxMonthlyInstalment").value(50000.0));
        as(alice, get("/api/loan/risk-preview").param("customerId", good).param("loanAmount", "100000")
            .param("monthlyIncome", "100000")).andExpect(status().isOk()).andExpect(jsonPath("$.grade").value("LOW"));
        String poor = customer(alice, s -> s < 600);
        as(alice, get("/api/loan/eligibility").param("customerId", poor).param("monthlyIncome", "100000"))
            .andExpect(jsonPath("$.eligible").value(false));
        as(alice, get("/api/loan/all")).andExpect(jsonPath("$.length()").value(0));
        as(newUser(), get("/api/loan/eligibility").param("customerId", good).param("monthlyIncome", "1000"))
            .andExpect(status().isNotFound());
    }

    @Test
    void approvedLoanCarriesRiskAndNotifiesTheApplicant() throws Exception {
        String alice = newUser();
        String c = customer(alice, s -> s >= 750);
        apply(alice, c, "100000", "200000").andExpect(status().isOk())
            .andExpect(jsonPath("$.decision").value("APPROVED"))
            .andExpect(jsonPath("$.riskGrade").value("LOW"))
            .andExpect(jsonPath("$.riskScore").isNumber());
        JsonNode notes = body(as(alice, get("/api/notifications")).andExpect(status().isOk()));
        assertEquals(1, notes.size());
        assertTrue(notes.get(0).get("title").asText().contains("APPROVED"));
        as(alice, get("/api/notifications/unread-count")).andExpect(jsonPath("$.unread").value(1));
        long id = notes.get(0).get("id").asLong();
        as(newUser(), put("/api/notifications/" + id + "/read")).andExpect(status().isNotFound());
        as(alice, put("/api/notifications/" + id + "/read")).andExpect(jsonPath("$.read").value(true));
    }

    @Test
    void fraudSignalsHoldALoanForReview() throws Exception {
        String alice = newUser();
        String c = customer(alice, s -> s >= 750);
        apply(alice, c, "50000", null).andExpect(jsonPath("$.decision").value("APPROVED"));
        // Same amount again within minutes: a duplicate application is never auto-approved.
        apply(alice, c, "50000", null).andExpect(status().isOk())
            .andExpect(jsonPath("$.decision").value("PENDING"))
            .andExpect(jsonPath("$.fraudFlags").value(org.hamcrest.Matchers.containsString("DUPLICATE")));
        // Amount above 5 years of stated income.
        String other = customer(alice, s -> s >= 750);
        apply(alice, other, "400000", "5000").andExpect(jsonPath("$.fraudFlags")
            .value(org.hamcrest.Matchers.containsString("INCOME_MISMATCH")));
    }

    @Test
    void documentsAreCheckedFingerprintedAndVerifiedByAnOfficer() throws Exception {
        String alice = newUser();
        String c = customer(alice, s -> true);
        upload(alice, c, "just text".getBytes(StandardCharsets.UTF_8), "id.pdf").andExpect(status().isBadRequest());
        long id = body(upload(alice, c, PDF, "id.pdf").andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andExpect(jsonPath("$.contentType").value("application/pdf"))
            .andExpect(jsonPath("$.sha256").doesNotExist())).get("id").asLong();

        // The same file for a second customer is flagged, and that customer's next loan is held.
        String c2 = customer(alice, s -> s >= 750);
        upload(alice, c2, PDF, "copy.pdf").andExpect(jsonPath("$.status").value("FLAGGED"));
        apply(alice, c2, "10000", null).andExpect(jsonPath("$.decision").value("PENDING"))
            .andExpect(jsonPath("$.fraudFlags").value(org.hamcrest.Matchers.containsString("SHARED_DOCUMENT")));

        as(alice, put("/api/documents/" + id + "/verify").param("status", "VERIFIED")).andExpect(status().isForbidden());
        String officer = officer();
        as(officer, get("/api/admin/documents/pending")).andExpect(status().isOk());
        as(officer, put("/api/documents/" + id + "/verify").param("status", "VERIFIED"))
            .andExpect(jsonPath("$.status").value("VERIFIED")).andExpect(jsonPath("$.verifiedBy").value("officer"));
        as(officer, put("/api/documents/" + id + "/verify").param("status", "REJECTED")).andExpect(status().isConflict());
        as(newUser(), get("/api/documents/customer/" + c)).andExpect(status().isNotFound());
        as(alice, get("/api/documents/customer/" + c)).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void officerSeesAnalyticsAuditAndReports() throws Exception {
        String alice = newUser();
        String c = customer(alice, s -> s >= 750);
        apply(alice, c, "100000", null).andExpect(status().isOk());

        as(alice, get("/api/admin/analytics")).andExpect(status().isForbidden());
        as(alice, get("/api/admin/reports/loans.csv")).andExpect(status().isForbidden());
        String officer = officer();
        as(officer, get("/api/admin/analytics")).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalApplications").isNumber())
            .andExpect(jsonPath("$.byDecision.APPROVED").isNumber())
            .andExpect(jsonPath("$.applicationsByMonth").isMap());
        JsonNode audit = body(as(officer, get("/api/admin/audit").param("limit", "50")).andExpect(status().isOk()));
        assertTrue(audit.size() > 0);
        assertTrue(audit.toString().contains("/api/loan/apply"));
        String csv = as(officer, get("/api/admin/reports/loans.csv")).andExpect(status().isOk())
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("loan-report.csv")))
            .andReturn().getResponse().getContentAsString();
        assertTrue(csv.startsWith("id,customerId,amount"));
        assertTrue(csv.contains(c));
    }

    @Test
    void csvCellsCannotInjectFormulas() {
        assertEquals("\"'=SUM(A1)\"", com.abhijeet.loan_approval_api.service.ReportServiceAccess.cell("=SUM(A1)"));
        assertEquals("\"a\"\"b\"", com.abhijeet.loan_approval_api.service.ReportServiceAccess.cell("a\"b"));
    }
}
