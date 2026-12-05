package com.jobhunter.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "candidate_profiles")
public class CandidateProfileEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", nullable = false, unique = true) private UserEntity user;
    private String headline;
    @Column(columnDefinition = "TEXT") private String summary;
    @Column(name = "years_of_experience", precision = 4, scale = 1) private BigDecimal yearsOfExperience;
    @Column(name = "current_location") private String currentLocation;
    @Column(name = "preferred_locations", columnDefinition = "TEXT") private String preferredLocations;
    @Column(name = "remote_preference") private String remotePreference;
    @Column(name = "notice_period_days") private Integer noticePeriodDays;
    @Column(name = "current_compensation") private String currentCompensation;
    @Column(name = "expected_compensation") private String expectedCompensation;
    @Column(name = "work_authorization") private String workAuthorization;
    @Column(name = "sponsorship_required") private Boolean sponsorshipRequired;
    @Column(name = "relocation_willing") private Boolean relocationWilling;
    @Column(name = "structured_json", columnDefinition = "TEXT") private String structuredJson;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist @PreUpdate void onSave() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }
    public String getHeadline() { return headline; }
    public void setHeadline(String headline) { this.headline = headline; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public BigDecimal getYearsOfExperience() { return yearsOfExperience; }
    public void setYearsOfExperience(BigDecimal yearsOfExperience) { this.yearsOfExperience = yearsOfExperience; }
    public String getCurrentLocation() { return currentLocation; }
    public void setCurrentLocation(String currentLocation) { this.currentLocation = currentLocation; }
    public String getPreferredLocations() { return preferredLocations; }
    public void setPreferredLocations(String preferredLocations) { this.preferredLocations = preferredLocations; }
    public String getRemotePreference() { return remotePreference; }
    public void setRemotePreference(String remotePreference) { this.remotePreference = remotePreference; }
    public Integer getNoticePeriodDays() { return noticePeriodDays; }
    public void setNoticePeriodDays(Integer noticePeriodDays) { this.noticePeriodDays = noticePeriodDays; }
    public String getCurrentCompensation() { return currentCompensation; }
    public void setCurrentCompensation(String currentCompensation) { this.currentCompensation = currentCompensation; }
    public String getExpectedCompensation() { return expectedCompensation; }
    public void setExpectedCompensation(String expectedCompensation) { this.expectedCompensation = expectedCompensation; }
    public String getWorkAuthorization() { return workAuthorization; }
    public void setWorkAuthorization(String workAuthorization) { this.workAuthorization = workAuthorization; }
    public Boolean getSponsorshipRequired() { return sponsorshipRequired; }
    public void setSponsorshipRequired(Boolean sponsorshipRequired) { this.sponsorshipRequired = sponsorshipRequired; }
    public Boolean getRelocationWilling() { return relocationWilling; }
    public void setRelocationWilling(Boolean relocationWilling) { this.relocationWilling = relocationWilling; }
    public String getStructuredJson() { return structuredJson; }
    public void setStructuredJson(String structuredJson) { this.structuredJson = structuredJson; }
    public Instant getUpdatedAt() { return updatedAt; }
}
