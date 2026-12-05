package com.jobhunter.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobhunter.domain.CandidateProfileEntity;
import com.jobhunter.domain.PendingAccountRegistrationEntity;
import com.jobhunter.domain.SearchPreferenceEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.repository.CandidateProfileRepository;
import com.jobhunter.repository.PendingAccountRegistrationRepository;
import com.jobhunter.repository.SearchPreferenceRepository;
import com.jobhunter.repository.UserRepository;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTests {
    @Mock private UserRepository userRepository;
    @Mock private CandidateProfileRepository profileRepository;
    @Mock private SearchPreferenceRepository preferenceRepository;
    @Mock private PendingAccountRegistrationRepository pendingRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JavaMailSender mailSender;

    @Test
    void registrationEmailIsSentAndCodeCanBeExchangedForOneTimeToken() {
        when(passwordEncoder.encode(anyString())).thenAnswer(invocation -> "bcrypt:" + invocation.getArgument(0));
        when(passwordEncoder.matches(anyString(), anyString())).thenAnswer(invocation ->
                ("bcrypt:" + invocation.getArgument(0)).equals(invocation.getArgument(1)));
        when(userRepository.existsByEmail("person@example.com")).thenReturn(false);
        AtomicReference<PendingAccountRegistrationEntity> savedPending = new AtomicReference<>();
        when(pendingRepository.findByEmailForUpdate("person@example.com"))
                .thenAnswer(invocation -> Optional.ofNullable(savedPending.get()));
        when(pendingRepository.saveAndFlush(any(PendingAccountRegistrationEntity.class)))
                .thenAnswer(invocation -> {
                    PendingAccountRegistrationEntity pending = invocation.getArgument(0);
                    savedPending.set(pending);
                    return pending;
                });
        AuthService service = service();

        var result = service.sendVerificationCode(new RegisterRequest("Candidate", "PERSON@example.com"));

        assertFalse(result.toString().matches(".*\\b\\d{6}\\b.*"));
        ArgumentCaptor<SimpleMailMessage> emailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(emailCaptor.capture());
        String text = emailCaptor.getValue().getText();
        String code = text.replaceAll("(?s).*code is: (\\d{6}).*", "$1");
        var verification = service.verifyEmailCode(new VerifyEmailRequest("person@example.com", code));
        assertEquals(43, verification.get("verificationToken").toString().length());
        assertFalse(savedPending.get().getOtpHash().isBlank());
    }

    @Test
    void registrationCodeCannotBeSentWhenSmtpSettingsAreMissing() {
        AuthService service = new AuthService(
                userRepository, profileRepository, preferenceRepository, pendingRepository,
                passwordEncoder, mailSender, "", "", "", true, "jobs@example.com");

        assertThrows(EmailDeliveryException.class, () -> service.sendVerificationCode(
                new RegisterRequest("Candidate", "person@example.com")));
    }

    @Test
    void rejectedSmtpLoginExplainsGmailAppPasswordRequirement() {
        when(userRepository.existsByEmail("person@example.com")).thenReturn(false);
        when(pendingRepository.findByEmailForUpdate("person@example.com")).thenReturn(Optional.empty());
        when(pendingRepository.saveAndFlush(any(PendingAccountRegistrationEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.doThrow(new MailAuthenticationException("SMTP authentication rejected"))
                .when(mailSender).send(any(SimpleMailMessage.class));

        EmailDeliveryException exception = assertThrows(EmailDeliveryException.class,
                () -> service().sendVerificationCode(new RegisterRequest("Candidate", "person@example.com")));

        org.junit.jupiter.api.Assertions.assertTrue(exception.getMessage().contains("16-character Google App Password"));
    }

    private AuthService service() {
        return new AuthService(userRepository, profileRepository, preferenceRepository, pendingRepository,
                passwordEncoder, mailSender, "smtp.example.com", "mailer", "smtp-password",
                true, "jobs@example.com");
    }
}
