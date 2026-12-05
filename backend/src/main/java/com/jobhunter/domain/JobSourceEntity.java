package com.jobhunter.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "job_sources")
public class JobSourceEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true) private String code;
    @Column(nullable = false) private String name;
    @Column(name = "provider_type", nullable = false) private String providerType;
    @Column(nullable = false) private boolean enabled = true;
    @Column(name = "supports_auto_apply", nullable = false) private boolean supportsAutoApply = false;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

    @PrePersist void onCreate() { createdAt = Instant.now(); }
    public Long getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getProviderType() { return providerType; }
    public void setProviderType(String providerType) { this.providerType = providerType; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isSupportsAutoApply() { return supportsAutoApply; }
    public void setSupportsAutoApply(boolean supportsAutoApply) { this.supportsAutoApply = supportsAutoApply; }
    public Instant getCreatedAt() { return createdAt; }
}
