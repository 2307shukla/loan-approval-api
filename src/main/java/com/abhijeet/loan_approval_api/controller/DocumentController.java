package com.abhijeet.loan_approval_api.controller;

import com.abhijeet.loan_approval_api.entity.CustomerDocument;
import com.abhijeet.loan_approval_api.service.DocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/documents")
@Tag(name = "Document Verification", description = "KYC documents: upload, automatic checks, officer verification")
public class DocumentController {

    private final DocumentService documents;

    public DocumentController(DocumentService documents) {
        this.documents = documents;
    }

    @Operation(summary = "Upload a KYC document",
               description = "PDF, PNG or JPEG up to 5 MB; type ID_PROOF, ADDRESS_PROOF, INCOME_PROOF or BANK_STATEMENT")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CustomerDocument upload(@RequestParam String customerId, @RequestParam String docType,
                                   @RequestParam("file") MultipartFile file) throws IOException {
        return documents.upload(customerId, docType, file);
    }

    @Operation(summary = "List a customer's documents")
    @GetMapping("/customer/{customerId}")
    public List<CustomerDocument> forCustomer(@PathVariable String customerId) {
        return documents.forCustomer(customerId);
    }

    @Operation(summary = "Verify or reject a document", description = "Officer only - status VERIFIED or REJECTED")
    @PutMapping("/{id}/verify")
    public CustomerDocument verify(@PathVariable Long id, @RequestParam String status,
                                   @RequestParam(required = false) String note) {
        return documents.verify(id, status, note);
    }
}
