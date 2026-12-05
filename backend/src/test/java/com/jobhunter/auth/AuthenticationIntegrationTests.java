package com.jobhunter.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class AuthenticationIntegrationTests {
    @Autowired private org.springframework.test.web.servlet.MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @MockitoBean private JavaMailSender mailSender;

    @DynamicPropertySource
    static void configureVerification(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", () -> "smtp.example.invalid");
        registry.add("spring.mail.username", () -> "integration-test");
        registry.add("spring.mail.password", () -> "integration-test-password");
        registry.add("spring.mail.properties.mail.smtp.auth", () -> "true");
        registry.add("app.auth.mail-from", () -> "jobs@example.invalid");
    }

    @Test
    @Transactional
    void registrationRequiresEmailVerificationThenSetsPasswordAndAllowsLaterPasswordLogin() throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode csrf = objectMapper.readTree(csrfResult.getResponse().getContentAsString());
        String csrfToken = csrf.get("token").asText();
        String email = "auth-integration-" + UUID.randomUUID() + "@example.invalid";
        String password = "integration-test-password";
        String registration = objectMapper.writeValueAsString(new RegisterRequest("Integration Candidate", email));

        mockMvc.perform(post("/api/v1/auth/register")
                        .cookie(new Cookie("XSRF-TOKEN", csrfToken))
                        .header(csrf.get("headerName").asText(), csrfToken)
                        .contentType("application/json")
                        .content(registration))
                .andExpect(status().isAccepted());
        org.junit.jupiter.api.Assertions.assertTrue(userRepository.findByEmail(email).isEmpty());
        ArgumentCaptor<SimpleMailMessage> emailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(emailCaptor.capture());
        String code = emailCaptor.getValue().getText().replaceAll("(?s).*code is: (\\d{6}).*", "$1");

        String verification = objectMapper.writeValueAsString(new VerifyEmailRequest(email, code));
        MvcResult verificationResult = mockMvc.perform(post("/api/v1/auth/register/verify")
                        .cookie(new Cookie("XSRF-TOKEN", csrfToken))
                        .header(csrf.get("headerName").asText(), csrfToken)
                        .contentType("application/json")
                        .content(verification))
                .andExpect(status().isOk())
                .andReturn();
        String verificationToken = objectMapper.readTree(
                verificationResult.getResponse().getContentAsString()).get("verificationToken").asText();

        String completion = objectMapper.writeValueAsString(
                new CompleteRegistrationRequest(email, verificationToken, password));
        MvcResult registrationResult = mockMvc.perform(post("/api/v1/auth/register/complete")
                        .cookie(new Cookie("XSRF-TOKEN", csrfToken))
                        .header(csrf.get("headerName").asText(), csrfToken)
                        .contentType("application/json")
                        .content(completion))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession session = (MockHttpSession) registrationResult.getRequest().getSession(false);
        org.junit.jupiter.api.Assertions.assertTrue(userRepository.findByEmail(email)
                .orElseThrow().getEmailVerifiedAt() != null);

        mockMvc.perform(get("/api/v1/auth/me").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/resumes/master").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/jobs").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/jobs/suggestions")
                        .param("q", "softwre enginer")
                        .session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/resumes/master"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/logout")
                        .session(session)
                        .cookie(new Cookie("XSRF-TOKEN", csrfToken))
                        .header(csrf.get("headerName").asText(), csrfToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/auth/me").session(session))
                .andExpect(status().isUnauthorized());
        MvcResult freshCsrfResult = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode freshCsrf = objectMapper.readTree(freshCsrfResult.getResponse().getContentAsString());
        String login = objectMapper.writeValueAsString(new LoginRequest(email, password));
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .cookie(new Cookie("XSRF-TOKEN", freshCsrf.get("token").asText()))
                        .header(freshCsrf.get("headerName").asText(), freshCsrf.get("token").asText())
                        .contentType("application/json")
                        .content(login))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession loginSession = (MockHttpSession) loginResult.getRequest().getSession(false);
        mockMvc.perform(get("/api/v1/auth/me").session(loginSession))
                .andExpect(status().isOk());
    }
}
