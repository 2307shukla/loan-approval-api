package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.Customer;
import com.abhijeet.loan_approval_api.entity.CustomerDocument;
import com.abhijeet.loan_approval_api.entity.LoanApplication;
import com.abhijeet.loan_approval_api.entity.Notification;
import com.abhijeet.loan_approval_api.repository.CustomerDocumentRepository;
import com.abhijeet.loan_approval_api.repository.LoanRepository;
import com.abhijeet.loan_approval_api.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class NewFeatureRulesTest {

    private static final BigDecimal INCOME = new BigDecimal("100000");

    @Test
    void riskFactorsCoverEveryBand() {
        RiskEngine.Risk noIncome = RiskEngine.assess(900, new BigDecimal("1000"), 12, null, null);
        assertTrue(noIncome.factors().contains("Income not stated"));
        RiskEngine.Risk zeroIncome = RiskEngine.assess(900, new BigDecimal("1000"), 12, BigDecimal.ONE, BigDecimal.ZERO);
        assertTrue(zeroIncome.factors().contains("Income not stated"));
        RiskEngine.Risk midDti = RiskEngine.assess(900, new BigDecimal("1000"), 12, new BigDecimal("35000"), INCOME);
        assertTrue(midDti.factors().get(0).contains("35%"));
        RiskEngine.Risk clean = RiskEngine.assess(900, new BigDecimal("1000"), 12, new BigDecimal("100"), INCOME);
        assertEquals(List.of("No risk factors found"), clean.factors());
        assertEquals(RiskEngine.LOW, clean.grade());
        RiskEngine.Risk worst = RiskEngine.assess(100, new BigDecimal("99000000"), 360, new BigDecimal("90000"), INCOME);
        assertEquals(RiskEngine.HIGH, worst.grade());
        assertTrue(worst.score() <= 100);
        assertEquals(RiskEngine.MEDIUM, RiskEngine.assess(600, new BigDecimal("1000"), 12, BigDecimal.ONE, INCOME).grade());
    }

    @Test
    void fileTypeComesFromContent() {
        assertEquals("application/pdf", DocumentService.detectType("%PDF-1.7".getBytes()));
        assertEquals("image/png", DocumentService.detectType(new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}));
        assertEquals("image/jpeg", DocumentService.detectType(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}));
        assertNull(DocumentService.detectType(new byte[] {1, 2}));
        assertNull(DocumentService.detectType("%PDX-".getBytes()));
        assertNull(DocumentService.detectType(new byte[] {(byte) 0x89, 'X', 'N', 'G', 0, 0, 0, 0}));
        assertNull(DocumentService.detectType(new byte[] {(byte) 0xFF, 0, 0}));
    }

    private DocumentService documentService(CustomerDocumentRepository repo) {
        AccessService access = mock(AccessService.class);
        when(access.username()).thenReturn("alice");
        when(access.requireCustomer(anyString())).thenReturn(new Customer());
        return new DocumentService(repo, access, mock(NotificationService.class));
    }

    @Test
    void uploadRejectsBadInput() {
        CustomerDocumentRepository repo = mock(CustomerDocumentRepository.class);
        DocumentService docs = documentService(repo);
        MockMultipartFile pdf = new MockMultipartFile("file", "a.pdf", "application/pdf", "%PDF-1.4".getBytes());
        assertThrows(IllegalArgumentException.class, () -> docs.upload("C1", "PASSPORT_SCAN", pdf));
        assertThrows(IllegalArgumentException.class, () -> docs.upload("C1", null, pdf));
        assertThrows(IllegalArgumentException.class, () -> docs.upload("C1", "ID_PROOF", null));
        assertThrows(IllegalArgumentException.class,
            () -> docs.upload("C1", "ID_PROOF", new MockMultipartFile("file", new byte[0])));
        byte[] big = new byte[(int) DocumentService.MAX_BYTES + 1];
        assertThrows(IllegalArgumentException.class,
            () -> docs.upload("C1", "ID_PROOF", new MockMultipartFile("file", "big.pdf", "application/pdf", big)));
    }

    @Test
    void uploadCleansTheFilename() throws Exception {
        CustomerDocumentRepository repo = mock(CustomerDocumentRepository.class);
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        DocumentService docs = documentService(repo);
        CustomerDocument saved = docs.upload("C1", "ID_PROOF",
            new MockMultipartFile("file", "..\\evil/<x>.pdf", "application/pdf", "%PDF-1.4".getBytes()));
        assertEquals("_x_.pdf", saved.getFilename());
        CustomerDocument unnamed = docs.upload("C1", "ID_PROOF",
            new MockMultipartFile("file", "", "application/pdf", "%PDF-1.4".getBytes()));
        assertEquals("document", unnamed.getFilename());
        String longName = "a".repeat(200) + ".pdf";
        assertEquals(120, docs.upload("C1", "ID_PROOF",
            new MockMultipartFile("file", longName, "application/pdf", "%PDF-1.4".getBytes())).getFilename().length());
    }

    @Test
    void verifyValidatesItsInput() {
        CustomerDocumentRepository repo = mock(CustomerDocumentRepository.class);
        DocumentService docs = documentService(repo);
        assertThrows(IllegalArgumentException.class, () -> docs.verify(1L, "MAYBE", null));
        assertThrows(IllegalArgumentException.class, () -> docs.verify(1L, "VERIFIED", "x".repeat(256)));
        when(repo.findById(9L)).thenReturn(Optional.empty());
        assertThrows(ResponseStatusException.class, () -> docs.verify(9L, "VERIFIED", null));
        CustomerDocument flagged = new CustomerDocument();
        flagged.setStatus("FLAGGED");
        flagged.setNote("reused file");
        when(repo.findById(2L)).thenReturn(Optional.of(flagged));
        assertEquals("REJECTED", docs.verify(2L, "REJECTED", " ").getStatus());
        assertEquals("reused file", flagged.getNote());
    }

    @Test
    void notificationsSkipMissingRecipientsAndTrimLongText() {
        NotificationRepository repo = mock(NotificationRepository.class);
        NotificationService service = new NotificationService(repo, mock(AccessService.class));
        service.notify(null, "t", "m");
        service.notify(" ", "t", "m");
        verify(repo, never()).save(any());
        service.notify("alice", "t", null);
        service.notify("alice", "t", "x".repeat(600));
        verify(repo, times(2)).save(argThat((Notification n) -> n.getMessage().length() <= 500));
    }

    @Test
    void csvCellsHandleNullsAndControlCharacters() {
        assertEquals("\"\"", ReportService.cell(null));
        assertEquals("\"'@cmd\"", ReportService.cell("@cmd"));
        assertEquals("\"'\tx\"", ReportService.cell("\tx"));
        assertEquals("\"plain\"", ReportService.cell("plain"));
    }

    private LoanApplication approved(String customer, String emi) {
        LoanApplication loan = new LoanApplication();
        loan.setCustomerId(customer);
        loan.setDecision(DecisionEngine.APPROVED);
        loan.setMonthlyInstallment(emi == null ? null : new BigDecimal(emi));
        loan.setLoanAmount(new BigDecimal("1000"));
        return loan;
    }

    @Test
    void eligibilityHandlesFullIncomeAndBounds() {
        LoanRepository loans = mock(LoanRepository.class);
        AccessService access = mock(AccessService.class);
        EligibilityService service = new EligibilityService(loans, access);
        String candidate = "C-good";
        while (CreditScoreService.scoreFor(candidate) < 700) {
            candidate = candidate + "x";
        }
        final String good = candidate;
        when(loans.findByCustomerIdIn(List.of(good))).thenReturn(List.of(approved(good, "60000"), approved(good, null)));
        assertFalse(service.check(good, INCOME, 60).eligible());
        when(loans.findByCustomerIdIn(List.of(good))).thenReturn(List.of());
        EligibilityService.Eligibility rich = service.check(good, new BigDecimal("10000000"), 60);
        assertEquals(new BigDecimal("1000000"), rich.maxLoanAmount());
        assertTrue(rich.reason().contains("limit"));
        assertTrue(service.check(good, new BigDecimal("10000"), 60).reason().contains("income"));
        assertThrows(IllegalArgumentException.class, () -> service.check(good, INCOME, 3));
        assertThrows(IllegalArgumentException.class, () -> service.check(good, INCOME, 400));
        assertThrows(IllegalArgumentException.class, () -> service.riskPreview(good, INCOME, 3, null));
        assertThrows(IllegalArgumentException.class, () -> service.riskPreview(good, INCOME, 400, null));
        assertNotNull(service.riskPreview(good, INCOME, 60, null));
        assertNotNull(service.riskPreview(good, INCOME, 60, INCOME));
    }

    @Test
    void fraudVelocityRuleFiresAfterThreeRecentApplications() {
        LoanRepository loans = mock(LoanRepository.class);
        CustomerDocumentRepository docs = mock(CustomerDocumentRepository.class);
        FraudDetector detector = new FraudDetector(loans, docs);
        LoanApplication old = approved("C1", "1");
        LoanApplication noDate = approved("C1", "1");
        old.setCreatedAt(LocalDateTime.now().minusDays(3));
        LoanApplication recent = approved("C1", "1");
        recent.setCreatedAt(LocalDateTime.now().minusHours(2));
        when(loans.findByCustomerIdIn(List.of("C1"))).thenReturn(List.of(old, noDate, recent, recent, recent));
        List<String> flags = detector.check("C1", new BigDecimal("5"), null);
        assertTrue(flags.get(0).startsWith("VELOCITY"));
        assertTrue(detector.check("C1", new BigDecimal("5"), new BigDecimal("1000000")).stream()
            .noneMatch(f -> f.startsWith("INCOME")));
    }
}
