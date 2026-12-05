package com.jobhunter.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "search_preferences")
public class SearchPreferenceEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", nullable = false, unique = true) private UserEntity user;
    @Column(name = "target_roles", columnDefinition = "TEXT") private String targetRoles;
    @Column(name = "required_skills", columnDefinition = "TEXT") private String requiredSkills;
    @Column(name = "preferred_locations", columnDefinition = "TEXT") private String preferredLocations;
    @Column(name = "work_modes", columnDefinition = "TEXT") private String workModes;
    @Column(name = "min_experience_years", precision = 4, scale = 1) private BigDecimal minExperienceYears;
    @Column(name = "max_experience_years", precision = 4, scale = 1) private BigDecimal maxExperienceYears;
    @Column(name = "auto_apply_min_score", nullable = false) private int autoApplyMinScore = 85;
    @Column(name = "review_min_score", nullable = false) private int reviewMinScore = 70;
    @Column(name = "weight_skills", nullable = false) private int weightSkills = 45;
    @Column(name = "weight_experience", nullable = false) private int weightExperience = 25;
    @Column(name = "weight_role", nullable = false) private int weightRole = 10;
    @Column(name = "weight_location", nullable = false) private int weightLocation = 10;
    @Column(name = "weight_education_domain", nullable = false) private int weightEducationDomain = 10;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist @PreUpdate void onSave() { updatedAt = Instant.now(); }
    public Long getId() { return id; }
    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }
    public String getTargetRoles() { return targetRoles; }
    public void setTargetRoles(String targetRoles) { this.targetRoles = targetRoles; }
    public String getRequiredSkills() { return requiredSkills; }
    public void setRequiredSkills(String requiredSkills) { this.requiredSkills = requiredSkills; }
    public String getPreferredLocations() { return preferredLocations; }
    public void setPreferredLocations(String preferredLocations) { this.preferredLocations = preferredLocations; }
    public String getWorkModes() { return workModes; }
    public void setWorkModes(String workModes) { this.workModes = workModes; }
    public BigDecimal getMinExperienceYears() { return minExperienceYears; }
    public void setMinExperienceYears(BigDecimal value) { minExperienceYears = value; }
    public BigDecimal getMaxExperienceYears() { return maxExperienceYears; }
    public void setMaxExperienceYears(BigDecimal value) { maxExperienceYears = value; }
    public int getAutoApplyMinScore() { return autoApplyMinScore; }
    public void setAutoApplyMinScore(int value) { autoApplyMinScore = value; }
    public int getReviewMinScore() { return reviewMinScore; }
    public void setReviewMinScore(int value) { reviewMinScore = value; }
    public int getWeightSkills() { return weightSkills; }
    public void setWeightSkills(int value) { weightSkills = value; }
    public int getWeightExperience() { return weightExperience; }
    public void setWeightExperience(int value) { weightExperience = value; }
    public int getWeightRole() { return weightRole; }
    public void setWeightRole(int value) { weightRole = value; }
    public int getWeightLocation() { return weightLocation; }
    public void setWeightLocation(int value) { weightLocation = value; }
    public int getWeightEducationDomain() { return weightEducationDomain; }
    public void setWeightEducationDomain(int value) { weightEducationDomain = value; }
    public Instant getUpdatedAt() { return updatedAt; }
}
