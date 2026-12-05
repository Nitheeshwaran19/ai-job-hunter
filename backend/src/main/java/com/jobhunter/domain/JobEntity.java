package com.jobhunter.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "jobs")
public class JobEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "source_id", nullable = false) private JobSourceEntity source;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "imported_by_user_id") private UserEntity importedBy;
    @Column(name = "external_id", nullable = false) private String externalId;
    @Column(name = "dedup_key", nullable = false) private String dedupKey;
    @Column(nullable = false) private String title;
    @Column(nullable = false) private String company;
    private String location;
    @Column(name = "work_mode") private String workMode;
    @Column(name = "compensation_text") private String compensationText;
    @Column(name = "apply_url", columnDefinition = "TEXT", nullable = false) private String applyUrl;
    @Column(name = "description_text", columnDefinition = "TEXT", nullable = false) private String descriptionText;
    @Column(name = "requirements_json", columnDefinition = "TEXT") private String requirementsJson;
    @Column(name = "match_score") private Integer matchScore;
    @Column(name = "matched_skills_json", columnDefinition = "TEXT") private String matchedSkillsJson;
    @Column(name = "missing_skills_json", columnDefinition = "TEXT") private String missingSkillsJson;
    @Column(name = "match_explanation", columnDefinition = "TEXT") private String matchExplanation;
    @Column(name = "mandatory_satisfied") private Boolean mandatorySatisfied;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private ApplicationStatus status = ApplicationStatus.DISCOVERED;
    @Column(name = "published_at") private Instant publishedAt;
    @Column(name = "expires_at") private Instant expiresAt;
    @Column(name = "discovered_at", nullable = false, updatable = false) private Instant discoveredAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() { Instant now = Instant.now(); discoveredAt = now; updatedAt = now; }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public JobSourceEntity getSource() { return source; }
    public void setSource(JobSourceEntity source) { this.source = source; }
    public UserEntity getImportedBy() { return importedBy; }
    public void setImportedBy(UserEntity importedBy) { this.importedBy = importedBy; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getDedupKey() { return dedupKey; }
    public void setDedupKey(String dedupKey) { this.dedupKey = dedupKey; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getWorkMode() { return workMode; }
    public void setWorkMode(String workMode) { this.workMode = workMode; }
    public String getCompensationText() { return compensationText; }
    public void setCompensationText(String compensationText) { this.compensationText = compensationText; }
    public String getApplyUrl() { return applyUrl; }
    public void setApplyUrl(String applyUrl) { this.applyUrl = applyUrl; }
    public String getDescriptionText() { return descriptionText; }
    public void setDescriptionText(String descriptionText) { this.descriptionText = descriptionText; }
    public String getRequirementsJson() { return requirementsJson; }
    public void setRequirementsJson(String requirementsJson) { this.requirementsJson = requirementsJson; }
    public Integer getMatchScore() { return matchScore; }
    public void setMatchScore(Integer matchScore) { this.matchScore = matchScore; }
    public String getMatchedSkillsJson() { return matchedSkillsJson; }
    public void setMatchedSkillsJson(String matchedSkillsJson) { this.matchedSkillsJson = matchedSkillsJson; }
    public String getMissingSkillsJson() { return missingSkillsJson; }
    public void setMissingSkillsJson(String missingSkillsJson) { this.missingSkillsJson = missingSkillsJson; }
    public String getMatchExplanation() { return matchExplanation; }
    public void setMatchExplanation(String matchExplanation) { this.matchExplanation = matchExplanation; }
    public Boolean getMandatorySatisfied() { return mandatorySatisfied; }
    public void setMandatorySatisfied(Boolean mandatorySatisfied) { this.mandatorySatisfied = mandatorySatisfied; }
    public ApplicationStatus getStatus() { return status; }
    public void setStatus(ApplicationStatus status) { this.status = status; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Instant getDiscoveredAt() { return discoveredAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
