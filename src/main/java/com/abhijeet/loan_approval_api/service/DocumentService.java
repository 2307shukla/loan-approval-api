package com.abhijeet.loan_approval_api.service;

import com.abhijeet.loan_approval_api.entity.CustomerDocument;
import com.abhijeet.loan_approval_api.repository.CustomerDocumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/**
 * KYC document verification: the file type is checked from its content (not its name), the file is
 * fingerprinted with SHA-256 to catch one document reused for different customers, and an officer
 * gives the final VERIFIED / REJECTED decision. File contents are not stored.
 */
@Service
public class DocumentService {

    public static final Set<String> TYPES = Set.of("ID_PROOF", "ADDRESS_PROOF", "INCOME_PROOF", "BANK_STATEMENT");
    static final long MAX_BYTES = 5L * 1024 * 1024;

    private final CustomerDocumentRepository documents;
    private final AccessService access;
    private final NotificationService notifications;

    public DocumentService(CustomerDocumentRepository documents, AccessService access,
                           NotificationService notifications) {
        this.documents = documents;
        this.access = access;
        this.notifications = notifications;
    }

    @Transactional
    public CustomerDocument upload(String customerId, String docType, MultipartFile file) throws IOException {
        Amounts.requireText(customerId, "Customer ID");
        if (docType == null || !TYPES.contains(docType)) {
            throw new IllegalArgumentException("Document type must be one of " + TYPES);
        }
        access.requireCustomer(customerId);
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("A non-empty file is required");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("File must be at most 5 MB");
        }
        byte[] bytes = file.getBytes();
        String detected = detectType(bytes);
        if (detected == null) {
            throw new IllegalArgumentException("Only PDF, PNG or JPEG files are accepted");
        }
        String hash = sha256(bytes);
        CustomerDocument doc = new CustomerDocument();
        doc.setCustomerId(customerId);
        doc.setDocType(docType);
        doc.setFilename(safeName(file.getOriginalFilename()));
        doc.setContentType(detected);
        doc.setSizeBytes((long) bytes.length);
        doc.setSha256(hash);
        doc.setUploadedBy(access.username());
        if (documents.existsBySha256AndCustomerIdNot(hash, customerId)) {
            doc.setStatus("FLAGGED");
            doc.setNote("The same file was already uploaded for another customer");
        } else {
            doc.setStatus("PENDING");
        }
        return documents.save(doc);
    }

    public List<CustomerDocument> forCustomer(String customerId) {
        access.requireCustomer(customerId);
        return documents.findByCustomerIdOrderById(customerId);
    }

    public List<CustomerDocument> awaitingReview() {
        List<CustomerDocument> pending = new java.util.ArrayList<>(documents.findByStatusOrderById("PENDING"));
        pending.addAll(documents.findByStatusOrderById("FLAGGED"));
        return pending;
    }

    @Transactional
    public CustomerDocument verify(Long id, String status, String note) {
        if (!"VERIFIED".equals(status) && !"REJECTED".equals(status)) {
            throw new IllegalArgumentException("Status must be VERIFIED or REJECTED");
        }
        if (note != null && note.length() > 255) {
            throw new IllegalArgumentException("Note must be at most 255 characters");
        }
        CustomerDocument doc = documents.findById(id)
            .orElseThrow(() -> AccessService.notFound("Document not found with ID: " + id));
        if (!"PENDING".equals(doc.getStatus()) && !"FLAGGED".equals(doc.getStatus())) {
            throw AccessService.conflict("Document has already been " + doc.getStatus().toLowerCase());
        }
        doc.setStatus(status);
        doc.setNote(note == null || note.isBlank() ? doc.getNote() : note);
        doc.setVerifiedBy(access.username());
        notifications.notify(doc.getUploadedBy(), "Document " + id + " " + status,
            doc.getDocType() + " for customer " + doc.getCustomerId());
        return doc;
    }

    /** Recognises the file by its first bytes, so a renamed file cannot pass as a PDF. */
    static String detectType(byte[] b) {
        if (b.length >= 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-') {
            return "application/pdf";
        }
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        return null;
    }

    private static String safeName(String name) {
        if (name == null || name.isBlank()) {
            return "document";
        }
        String base = name.replaceAll("^.*[/\\\\]", "").replaceAll("[^A-Za-z0-9._ -]", "_");
        return base.length() > 120 ? base.substring(0, 120) : base;
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
