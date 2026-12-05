package com.jobhunter.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "applications")
public class ApplicationEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", nullable = false) private UserEntity user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "job_id", nullable = false) private JobEntity job;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "resume_id") private ResumeEntity resume;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private ApplicationStatus status;
    @Column(name = "tailored_resume_text", columnDefinition = "TEXT") private String tailoredResumeText;
    @Column(name = "cover_letter_text", columnDefinition = "TEXT") private String coverLetterText;
    @Column(name = "tailoring_notes_json", columnDefinition = "TEXT") private String tailoringNotesJson;
    @Column(name = "missing_answers_json", columnDefinition = "TEXT") private String missingAnswersJson;
    @Column(name = "external_submission_ref") private String externalSubmissionRef;
    @Column(name = "error_message", columnDefinition = "TEXT") private String errorMessage;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @Column(name = "applied_at") private Instant appliedAt;

    @PrePersist void onCreate() { Instant now = Instant.now(); createdAt = now; updatedAt = now; }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }
    public JobEntity getJob() { return job; }
    public void setJob(JobEntity job) { this.job = job; }
    public ResumeEntity getResume() { return resume; }
    public void setResume(ResumeEntity resume) { this.resume = resume; }
    public ApplicationStatus getStatus() { return status; }
    public void setStatus(ApplicationStatus status) { this.status = status; }
    public String getTailoredResumeText() { return tailoredResumeText; }
    public void setTailoredResumeText(String tailoredResumeText) { this.tailoredResumeText = tailoredResumeText; }
    public String getCoverLetterText() { return coverLetterText; }
    public void setCoverLetterText(String coverLetterText) { this.coverLetterText = coverLetterText; }
    public String getTailoringNotesJson() { return tailoringNotesJson; }
    public void setTailoringNotesJson(String tailoringNotesJson) { this.tailoringNotesJson = tailoringNotesJson; }
    public String getMissingAnswersJson() { return missingAnswersJson; }
    public void setMissingAnswersJson(String missingAnswersJson) { this.missingAnswersJson = missingAnswersJson; }
    public String getExternalSubmissionRef() { return externalSubmissionRef; }
    public void setExternalSubmissionRef(String externalSubmissionRef) { this.externalSubmissionRef = externalSubmissionRef; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getAppliedAt() { return appliedAt; }
    public void setAppliedAt(Instant appliedAt) { this.appliedAt = appliedAt; }
}
