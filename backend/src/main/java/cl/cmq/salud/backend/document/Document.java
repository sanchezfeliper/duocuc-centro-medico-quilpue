package cl.cmq.salud.backend.document;

import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;

@Entity @Table(name = "document")
public class Document {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "owner_rut", nullable = false, length = 16) private String ownerRut;
    @Column(name = "uploaded_by_rut", nullable = false, length = 16) private String uploadedByRut;
    @Column(name = "assigned_center", length = 160) private String assignedCenter;
    @Column(name = "file_name", nullable = false, length = 255) private String fileName;
    @Column(name = "content_type", nullable = false, length = 100) private String contentType;
    @Column(nullable = false, length = 8) private String format;
    @Column(nullable = false, length = 32) private String status;
    @Column(length = 120) private String category;
    @Column(length = 1000) private String description;
    @Column(name = "object_key", nullable = false, unique = true, length = 80) private String objectKey;
    @Column(name = "uploaded_at", nullable = false) private Instant uploadedAt;
    @Column(name = "review_comment", length = 1000) private String reviewComment;
    @Column(name = "reviewed_by_rut", length = 16) private String reviewedByRut;
    @Column(name = "reviewed_at") private Instant reviewedAt;

    protected Document() {}

    public Document(String ownerRut, String uploadedByRut, String assignedCenter, String fileName,
            String contentType, String format, String status, String category, String description, String objectKey) {
        this.ownerRut = ownerRut; this.uploadedByRut = uploadedByRut; this.assignedCenter = assignedCenter;
        this.fileName = fileName; this.contentType = contentType; this.format = format; this.status = status;
        this.category = category; this.description = description; this.objectKey = objectKey; this.uploadedAt = Instant.now();
    }

    public void review(String decision, String comment, String reviewerRut) {
        this.status = decision; this.reviewComment = comment; this.reviewedByRut = reviewerRut; this.reviewedAt = Instant.now();
    }
    public Long getId() { return id; }
    public String getOwnerRut() { return ownerRut; }
    public String getUploadedByRut() { return uploadedByRut; }
    public String getAssignedCenter() { return assignedCenter; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public String getFormat() { return format; }
    public String getStatus() { return status; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public String getObjectKey() { return objectKey; }
    public Instant getUploadedAt() { return uploadedAt; }
    public String getReviewComment() { return reviewComment; }
}
