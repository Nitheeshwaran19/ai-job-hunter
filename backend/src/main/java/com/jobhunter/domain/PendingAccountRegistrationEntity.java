package com.jobhunter.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "pending_account_registrations")
public class PendingAccountRegistrationEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true) private String email;
    @Column(name = "full_name", nullable = false) private String fullName;
    @Column(name = "otp_hash", nullable = false, length = 100) private String otpHash;
    @Column(name = "otp_expires_at", nullable = false) private Instant otpExpiresAt;
    @Column(name = "last_sent_at", nullable = false) private Instant lastSentAt;
    @Column(name = "send_window_started_at", nullable = false) private Instant sendWindowStartedAt;
    @Column(name = "sends_in_window", nullable = false) private int sendsInWindow;
    @Column(name = "failed_attempts", nullable = false) private int failedAttempts;
    @Column(name = "verification_token_hash", length = 100) private String verificationTokenHash;
    @Column(name = "verification_expires_at") private Instant verificationExpiresAt;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getOtpHash() { return otpHash; }
    public void setOtpHash(String otpHash) { this.otpHash = otpHash; }
    public Instant getOtpExpiresAt() { return otpExpiresAt; }
    public void setOtpExpiresAt(Instant otpExpiresAt) { this.otpExpiresAt = otpExpiresAt; }
    public Instant getLastSentAt() { return lastSentAt; }
    public void setLastSentAt(Instant lastSentAt) { this.lastSentAt = lastSentAt; }
    public Instant getSendWindowStartedAt() { return sendWindowStartedAt; }
    public void setSendWindowStartedAt(Instant sendWindowStartedAt) { this.sendWindowStartedAt = sendWindowStartedAt; }
    public int getSendsInWindow() { return sendsInWindow; }
    public void setSendsInWindow(int sendsInWindow) { this.sendsInWindow = sendsInWindow; }
    public int getFailedAttempts() { return failedAttempts; }
    public void setFailedAttempts(int failedAttempts) { this.failedAttempts = failedAttempts; }
    public String getVerificationTokenHash() { return verificationTokenHash; }
    public void setVerificationTokenHash(String verificationTokenHash) { this.verificationTokenHash = verificationTokenHash; }
    public Instant getVerificationExpiresAt() { return verificationExpiresAt; }
    public void setVerificationExpiresAt(Instant verificationExpiresAt) { this.verificationExpiresAt = verificationExpiresAt; }
}
