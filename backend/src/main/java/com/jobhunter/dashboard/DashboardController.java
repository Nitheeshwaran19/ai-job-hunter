package com.jobhunter.dashboard;

import com.jobhunter.domain.ApplicationEntity;
import com.jobhunter.domain.ApplicationStatus;
import com.jobhunter.domain.JobEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.config.CurrentUserService;
import com.jobhunter.repository.ApplicationRepository;
import com.jobhunter.repository.JobRepository;
import com.jobhunter.repository.UserJobMatchRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {
    private final CurrentUserService currentUserService;
    private final JobRepository jobRepository;
    private final ApplicationRepository applicationRepository;
    private final UserJobMatchRepository userJobMatchRepository;

    public DashboardController(CurrentUserService currentUserService,
                               JobRepository jobRepository,
                               ApplicationRepository applicationRepository,
                               UserJobMatchRepository userJobMatchRepository) {
        this.currentUserService = currentUserService;
        this.jobRepository = jobRepository;
        this.applicationRepository = applicationRepository;
        this.userJobMatchRepository = userJobMatchRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Map<String, Object> getSummary() {
        UserEntity user = currentUserService.requireCurrentUser();
        long totalDiscovered = jobRepository.countByImportedByIsNull()
                + jobRepository.countByImportedById(user.getId());
        long newJobs = jobRepository.countByStatusAndImportedByIsNull(ApplicationStatus.DISCOVERED)
                + jobRepository.countByStatusAndImportedById(ApplicationStatus.DISCOVERED, user.getId());
        long strongMatches = userJobMatchRepository.countByUserIdAndMatchScoreGreaterThanEqual(user.getId(), 80);

        List<ApplicationEntity> applications =
                applicationRepository.findByUserIdOrderByUpdatedAtDesc(user.getId());

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalDiscovered", totalDiscovered);
        summary.put("newJobs", newJobs);
        summary.put("strongMatches", strongMatches);
        summary.put("applicationsCount", applications.size());
        summary.put("needsInputCount", applications.stream()
                .filter(application -> application.getStatus() == ApplicationStatus.NEEDS_USER_INPUT).count());
        summary.put("interviewsCount", applications.stream()
                .filter(application -> application.getStatus() == ApplicationStatus.INTERVIEW).count());
        summary.put("rejectedCount", applications.stream()
                .filter(application -> application.getStatus() == ApplicationStatus.REJECTED).count());
        summary.put("offersCount", applications.stream()
                .filter(application -> application.getStatus() == ApplicationStatus.OFFER).count());
        return summary;
    }
}
