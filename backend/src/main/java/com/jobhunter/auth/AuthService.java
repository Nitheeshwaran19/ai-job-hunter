package com.jobhunter.auth;

import com.jobhunter.domain.CandidateProfileEntity;
import com.jobhunter.domain.PendingAccountRegistrationEntity;
import com.jobhunter.domain.SearchPreferenceEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.repository.CandidateProfileRepository;
import com.jobhunter.repository.PendingAccountRegistrationRepository;
import com.jobhunter.repository.SearchPreferenceRepository;
import com.jobhunter.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private static final Duration OTP_LIFETIME = Duration.ofMinutes(10);
    private static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    private static final Duration SEND_WINDOW = Duration.ofHours(1);
    private static final int MAX_SENDS_PER_WINDOW = 3;
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final Duration VERIFICATION_TOKEN_LIFETIME = Duration.ofMinutes(10);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final SearchPreferenceRepository searchPreferenceRepository;
    private final PendingAccountRegistrationRepository pendingRegistrationRepository;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender mailSender;
    private final String smtpHost;
    private final String smtpUsername;
    private final String smtpPassword;
    private final boolean smtpAuth;
    private final String mailFrom;

    public AuthService(UserRepository userRepository,
                       CandidateProfileRepository candidateProfileRepository,
                       SearchPreferenceRepository searchPreferenceRepository,
                       PendingAccountRegistrationRepository pendingRegistrationRepository,
                       PasswordEncoder passwordEncoder,
                       JavaMailSender mailSender,
                       @Value("${spring.mail.host:}") String smtpHost,
                       @Value("${spring.mail.username:}") String smtpUsername,
                       @Value("${spring.mail.password:}") String smtpPassword,
                       @Value("${spring.mail.properties.mail.smtp.auth:true}") boolean smtpAuth,
                       @Value("${app.auth.mail-from:}") String mailFrom) {
        this.userRepository = userRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.searchPreferenceRepository = searchPreferenceRepository;
        this.pendingRegistrationRepository = pendingRegistrationRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
        this.smtpHost = smtpHost;
        this.smtpUsername = smtpUsername;
        this.smtpPassword = smtpPassword;
        this.smtpAuth = smtpAuth;
        this.mailFrom = mailFrom;
    }

    @Transactional
    public Map<String, Object> sendVerificationCode(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String fullName = request.fullName().trim();
        if (fullName.isBlank()) throw new IllegalArgumentException("Enter your name.");
        validateMailConfiguration();

        if (userRepository.existsByEmail(email)) {
            return Map.of("message", "If this email can be registered, a verification code has been sent.");
        }

        Instant now = Instant.now();
        PendingAccountRegistrationEntity pending = pendingRegistrationRepository.findByEmailForUpdate(email)
                .orElseGet(PendingAccountRegistrationEntity::new);
        if (pending.getEmail() != null) {
            Duration sinceLastSend = Duration.between(pending.getLastSentAt(), now);
            if (sinceLastSend.compareTo(RESEND_COOLDOWN) < 0) {
                long secondsRemaining = Math.max(1, RESEND_COOLDOWN.minus(sinceLastSend).toSeconds());
                throw new IllegalArgumentException(
                        "Please wait " + secondsRemaining + " seconds before requesting another code.");
            }
            if (Duration.between(pending.getSendWindowStartedAt(), now).compareTo(SEND_WINDOW) >= 0) {
                pending.setSendWindowStartedAt(now);
                pending.setSendsInWindow(0);
            }
            if (pending.getSendsInWindow() >= MAX_SENDS_PER_WINDOW) {
                throw new IllegalArgumentException("Too many codes requested. Try again in about an hour.");
            }
        }

        String code = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
        pending.setEmail(email);
        pending.setFullName(fullName);
        pending.setOtpHash(passwordEncoder.encode(code));
        pending.setOtpExpiresAt(now.plus(OTP_LIFETIME));
        pending.setLastSentAt(now);
        pending.setSendWindowStartedAt(pending.getSendWindowStartedAt() == null
                ? now : pending.getSendWindowStartedAt());
        pending.setSendsInWindow(pending.getSendsInWindow() + 1);
        pending.setFailedAttempts(0);
        pending.setVerificationTokenHash(null);
        pending.setVerificationExpiresAt(null);
        pendingRegistrationRepository.saveAndFlush(pending);
        sendVerificationEmail(email, fullName, code);
        return Map.of("message", "If this email can be registered, a verification code has been sent.");
    }

    @Transactional
    public Map<String, Object> verifyEmailCode(VerifyEmailRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        PendingAccountRegistrationEntity pending = pendingRegistrationRepository.findByEmailForUpdate(email)
                .orElse(null);
        if (pending == null || userRepository.existsByEmail(email)) return invalidCode();

        Instant now = Instant.now();
        if (!pending.getOtpExpiresAt().isAfter(now)
                || pending.getFailedAttempts() >= MAX_FAILED_ATTEMPTS) {
            pendingRegistrationRepository.delete(pending);
            return invalidCode();
        }

        if (!passwordEncoder.matches(request.code(), pending.getOtpHash())) {
            int failedAttempts = pending.getFailedAttempts() + 1;
            pending.setFailedAttempts(failedAttempts);
            if (failedAttempts >= MAX_FAILED_ATTEMPTS) pendingRegistrationRepository.delete(pending);
            else pendingRegistrationRepository.save(pending);
            return invalidCode();
        }

        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String verificationToken = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        pending.setOtpExpiresAt(now);
        pending.setVerificationTokenHash(passwordEncoder.encode(verificationToken));
        pending.setVerificationExpiresAt(now.plus(VERIFICATION_TOKEN_LIFETIME));
        pendingRegistrationRepository.save(pending);
        return Map.of("verificationToken", verificationToken);
    }

    @Transactional
    public UserEntity completeRegistration(CompleteRegistrationRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password must be no more than 72 bytes.");
        }
        PendingAccountRegistrationEntity pending = pendingRegistrationRepository.findByEmailForUpdate(email)
                .orElseThrow(() -> new IllegalArgumentException("Email verification expired. Request a new code."));
        Instant now = Instant.now();
        if (pending.getVerificationTokenHash() == null
                || pending.getVerificationExpiresAt() == null
                || !pending.getVerificationExpiresAt().isAfter(now)) {
            pendingRegistrationRepository.delete(pending);
            throw new IllegalArgumentException("Email verification expired. Request a new code.");
        }
        if (!passwordEncoder.matches(request.verificationToken(), pending.getVerificationTokenHash())) {
            throw new IllegalArgumentException("Email verification expired. Verify your email again.");
        }
        if (userRepository.existsByEmail(email)) {
            pendingRegistrationRepository.delete(pending);
            throw new IllegalArgumentException("This email already has an account. Sign in instead.");
        }

        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setFullName(pending.getFullName());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setEmailVerifiedAt(now);
        user = userRepository.save(user);

        CandidateProfileEntity profile = new CandidateProfileEntity();
        profile.setUser(user);
        candidateProfileRepository.save(profile);

        SearchPreferenceEntity preferences = new SearchPreferenceEntity();
        preferences.setUser(user);
        searchPreferenceRepository.save(preferences);
        pendingRegistrationRepository.delete(pending);
        return user;
    }

    public Map<String, Object> toPublicAccount(UserEntity user) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("id", user.getId());
        response.put("email", user.getEmail());
        response.put("fullName", user.getFullName());
        return response;
    }

    private Map<String, Object> invalidCode() {
        return Map.of("message", "That code is invalid or expired. Request a new code and try again.");
    }

    private void sendVerificationEmail(String email, String fullName, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(email);
        message.setSubject("Your AI Job Hunter verification code");
        message.setText("Hi " + fullName + ",\n\n"
                + "Your AI Job Hunter email verification code is: " + code + "\n\n"
                + "This code expires in 10 minutes. If you did not request it, you can ignore this email.");
        try {
            mailSender.send(message);
        } catch (MailException exception) {
            if (exception instanceof MailAuthenticationException) {
                throw new EmailDeliveryException(
                        "Gmail rejected the SMTP login. Check MAIL_USERNAME and replace MAIL_PASSWORD with the full 16-character Google App Password, without spaces.",
                        exception);
            }
            throw new EmailDeliveryException(
                    "The SMTP server could not send the verification email. Check your provider's SMTP host, port, login, app password, and allowed sender address.",
                    exception);
        }
    }

    private void validateMailConfiguration() {
        ArrayList<String> missingSettings = new ArrayList<>();
        if (smtpHost == null || smtpHost.isBlank()) missingSettings.add("MAIL_HOST");
        if (mailFrom == null || mailFrom.isBlank()) missingSettings.add("MAIL_FROM");
        if (smtpAuth && (smtpUsername == null || smtpUsername.isBlank())) {
            missingSettings.add("MAIL_USERNAME");
        }
        if (smtpAuth && (smtpPassword == null || smtpPassword.isBlank())) {
            missingSettings.add("MAIL_PASSWORD");
        }
        if (!missingSettings.isEmpty()) {
            throw new EmailDeliveryException(
                    "Email setup is incomplete. Add " + String.join(", ", missingSettings)
                            + " to the project-root .env file, then restart the backend. "
                            + "For Gmail, MAIL_PASSWORD must be a Google App Password.",
                    null);
        }
    }
}
