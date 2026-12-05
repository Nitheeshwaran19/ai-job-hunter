package com.jobhunter.dashboard;

import com.jobhunter.domain.ApplicationEntity;
import com.jobhunter.domain.ApplicationStatus;
import com.jobhunter.domain.JobEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.repository.ApplicationRepository;
import com.jobhunter.repository.JobRepository;
import com.jobhunter.repository.UserRepository;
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
    private static final String DEFAULT_USER_EMAIL = "local.candidate@example.com";
    private final UserRepository userRepository;
    private final JobRepository jobRepository;
    private final ApplicationRepository applicationRepository;

    public DashboardController(UserRepository userRepository,
                               JobRepository jobRepository,
                               ApplicationRepository applicationRepository) {
        this.userRepository = userRepository;
        this.jobRepository = jobRepository;
        this.applicationRepository = applicationRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Map<String, Object> getSummary() {
        List<JobEntity> jobs = jobRepository.findAll();
        long totalDiscovered = jobs.size();
        long newJobs = jobs.stream().filter(job -> job.getStatus() == ApplicationStatus.DISCOVERED).count();
        long strongMatches = jobs.stream().filter(job -> job.getMatchScore() != null && job.getMatchScore() >= 80).count();

        UserEntity user = userRepository.findByEmail(DEFAULT_USER_EMAIL).orElse(null);
        List<ApplicationEntity> applications = user == null
                ? List.of()
                : applicationRepository.findByUserIdOrderByUpdatedAtDesc(user.getId());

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
