package com.jobhunter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.application.ApplicationStatusUpdateRequest;
import com.jobhunter.application.ApplicationWorkflowService;
import com.jobhunter.application.ApplicationProvider;
import com.jobhunter.application.ResumeTailoringService;
import com.jobhunter.config.ResourceNotFoundException;
import com.jobhunter.config.CurrentUserService;
import com.jobhunter.domain.ApplicationEntity;
import com.jobhunter.domain.ApplicationEventEntity;
import com.jobhunter.domain.ApplicationStatus;
import com.jobhunter.domain.JobEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.repository.ApplicationEventRepository;
import com.jobhunter.repository.ApplicationRepository;
import com.jobhunter.repository.CandidateProfileRepository;
import com.jobhunter.repository.JobRepository;
import com.jobhunter.repository.ResumeRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ApplicationStatusTransitionTests {
    private final UserEntity signedInUser = signedInUser();

    @Test
    void statusUpdatePersistsStatusAndAuditEvent() {
        ApplicationRepository applications = mock(ApplicationRepository.class);
        ApplicationEventRepository events = mock(ApplicationEventRepository.class);
        ApplicationEntity application = applicationInStatus(ApplicationStatus.READY_TO_APPLY);
        when(applications.findByIdAndUserId(8L, 42L)).thenReturn(Optional.of(application));
        when(applications.save(application)).thenReturn(application);

        ApplicationWorkflowService service = service(applications, events);
        service.updateApplicationStatus(
                8L, new ApplicationStatusUpdateRequest(ApplicationStatus.APPLIED, "Submitted manually."));

        assertEquals(ApplicationStatus.APPLIED, application.getStatus());
        assertNotNull(application.getAppliedAt());
        var eventCaptor = org.mockito.ArgumentCaptor.forClass(ApplicationEventEntity.class);
        verify(events).save(eventCaptor.capture());
        assertEquals(ApplicationStatus.READY_TO_APPLY, eventCaptor.getValue().getFromStatus());
        assertEquals(ApplicationStatus.APPLIED, eventCaptor.getValue().getToStatus());
        assertEquals("Submitted manually.", eventCaptor.getValue().getDetails());
    }

    @Test
    void terminalStatusCannotBeChangedAndDoesNotCreateEvent() {
        ApplicationRepository applications = mock(ApplicationRepository.class);
        ApplicationEventRepository events = mock(ApplicationEventRepository.class);
        ApplicationEntity application = applicationInStatus(ApplicationStatus.REJECTED);
        when(applications.findByIdAndUserId(8L, 42L)).thenReturn(Optional.of(application));
        ApplicationWorkflowService service = service(applications, events);

        assertThrows(IllegalArgumentException.class, () -> service.updateApplicationStatus(
                8L, new ApplicationStatusUpdateRequest(ApplicationStatus.OFFER, "Unexpected transition.")));

        verify(events, never()).save(any(ApplicationEventEntity.class));
    }

    @Test
    void applicationWithMissingProfileAnswersCannotBeMarkedReady() {
        ApplicationRepository applications = mock(ApplicationRepository.class);
        ApplicationEventRepository events = mock(ApplicationEventRepository.class);
        CandidateProfileRepository profiles = mock(CandidateProfileRepository.class);
        ApplicationEntity application = applicationInStatus(ApplicationStatus.NEEDS_USER_INPUT);
        application.setUser(new UserEntity());
        when(applications.findByIdAndUserId(8L, 42L)).thenReturn(Optional.of(application));
        when(profiles.findByUserId(null)).thenReturn(Optional.empty());

        ApplicationWorkflowService service = service(applications, events, profiles);

        assertThrows(IllegalArgumentException.class, () -> service.updateApplicationStatus(
                8L, new ApplicationStatusUpdateRequest(ApplicationStatus.READY_TO_APPLY, "Profile completed.")));

        verify(events, never()).save(any(ApplicationEventEntity.class));
    }

    @Test
    void applicationFromAnotherAccountIsNotFound() {
        ApplicationRepository applications = mock(ApplicationRepository.class);
        when(applications.findByIdAndUserId(8L, 42L)).thenReturn(Optional.empty());
        ApplicationWorkflowService service = service(applications, mock(ApplicationEventRepository.class));

        assertThrows(ResourceNotFoundException.class, () -> service.getApplicationDetail(8L));

        verify(applications, never()).findById(8L);
    }

    private ApplicationWorkflowService service(
            ApplicationRepository applications, ApplicationEventRepository events) {
        return service(applications, events, mock(CandidateProfileRepository.class));
    }

    private ApplicationWorkflowService service(
            ApplicationRepository applications,
            ApplicationEventRepository events,
            CandidateProfileRepository profiles) {
        return new ApplicationWorkflowService(
                currentUserService(),
                mock(JobRepository.class),
                mock(ResumeRepository.class),
                profiles,
                applications,
                events,
                mock(ResumeTailoringService.class),
                mock(ApplicationProvider.class),
                new ObjectMapper());
    }

    private CurrentUserService currentUserService() {
        CurrentUserService currentUserService = mock(CurrentUserService.class);
        when(currentUserService.requireCurrentUser()).thenReturn(signedInUser);
        return currentUserService;
    }

    private static UserEntity signedInUser() {
        UserEntity user = new UserEntity();
        org.springframework.test.util.ReflectionTestUtils.setField(user, "id", 42L);
        return user;
    }

    private ApplicationEntity applicationInStatus(ApplicationStatus status) {
        ApplicationEntity application = new ApplicationEntity();
        application.setStatus(status);
        application.setJob(new JobEntity());
        return application;
    }
}
