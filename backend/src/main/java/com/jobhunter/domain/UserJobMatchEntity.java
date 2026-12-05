package com.jobhunter.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "job_match_results",
        uniqueConstraints = @UniqueConstraint(name = "uq_user_job_match", columnNames = {"user_id", "job_id"}))
public class UserJobMatchEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", nullable = false) private UserEntity user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "job_id", nullable = false) private JobEntity job;
    @Column(name = "match_score", nullable = false) private int matchScore;
    @Column(name = "matched_skills_json", columnDefinition = "TEXT") private String matchedSkillsJson;
    @Column(name = "missing_skills_json", columnDefinition = "TEXT") private String missingSkillsJson;
    @Column(name = "match_explanation", columnDefinition = "TEXT") private String matchExplanation;
    @Column(name = "mandatory_satisfied") private Boolean mandatorySatisfied;
    @Column(nullable = false) private String decision;
    @Column(name = "matching_status", nullable = false) private String matchingStatus;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist @PreUpdate void onSave() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }
    public JobEntity getJob() { return job; }
    public void setJob(JobEntity job) { this.job = job; }
    public int getMatchScore() { return matchScore; }
    public void setMatchScore(int matchScore) { this.matchScore = matchScore; }
    public String getMatchedSkillsJson() { return matchedSkillsJson; }
    public void setMatchedSkillsJson(String matchedSkillsJson) { this.matchedSkillsJson = matchedSkillsJson; }
    public String getMissingSkillsJson() { return missingSkillsJson; }
    public void setMissingSkillsJson(String missingSkillsJson) { this.missingSkillsJson = missingSkillsJson; }
    public String getMatchExplanation() { return matchExplanation; }
    public void setMatchExplanation(String matchExplanation) { this.matchExplanation = matchExplanation; }
    public Boolean getMandatorySatisfied() { return mandatorySatisfied; }
    public void setMandatorySatisfied(Boolean mandatorySatisfied) { this.mandatorySatisfied = mandatorySatisfied; }
    public String getDecision() { return decision; }
    public void setDecision(String decision) { this.decision = decision; }
    public String getMatchingStatus() { return matchingStatus; }
    public void setMatchingStatus(String matchingStatus) { this.matchingStatus = matchingStatus; }
}
