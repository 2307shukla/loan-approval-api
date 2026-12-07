package com.abhijeet.loan_approval_api.controller;

import com.abhijeet.loan_approval_api.entity.AuditEvent;
import com.abhijeet.loan_approval_api.entity.CustomerDocument;
import com.abhijeet.loan_approval_api.repository.AuditEventRepository;
import com.abhijeet.loan_approval_api.service.AnalyticsService;
import com.abhijeet.loan_approval_api.service.DocumentService;
import com.abhijeet.loan_approval_api.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin", description = "Officer only: analytics, audit trail, reports and the review queue")
public class AdminController {

    private final AnalyticsService analytics;
    private final AuditEventRepository audit;
    private final ReportService reports;
    private final DocumentService documents;

    public AdminController(AnalyticsService analytics, AuditEventRepository audit, ReportService reports,
                           DocumentService documents) {
        this.analytics = analytics;
        this.audit = audit;
        this.reports = reports;
        this.documents = documents;
    }

    @Operation(summary = "Portfolio analytics", description = "Cached for 30 seconds")
    @GetMapping("/analytics")
    public AnalyticsService.Analytics analytics() {
        return analytics.compute();
    }

    @Operation(summary = "Audit trail", description = "Latest state-changing API calls, newest first")
    @GetMapping("/audit")
    public List<AuditEvent> audit(@RequestParam(defaultValue = "100") int limit) {
        return audit.findByOrderByIdDesc(PageRequest.of(0, Math.max(1, Math.min(limit, 500))));
    }

    @Operation(summary = "Documents awaiting review", description = "PENDING and FLAGGED documents")
    @GetMapping("/documents/pending")
    public List<CustomerDocument> pendingDocuments() {
        return documents.awaitingReview();
    }

    @Operation(summary = "Loan portfolio report (CSV)")
    @GetMapping(value = "/reports/loans.csv", produces = "text/csv")
    public ResponseEntity<String> loansCsv() {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"loan-report.csv\"")
            .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
            .body(reports.loansCsv());
    }
}
