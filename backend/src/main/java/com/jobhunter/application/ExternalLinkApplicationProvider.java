package com.jobhunter.application;

import com.jobhunter.domain.ApplicationEntity;
import com.jobhunter.domain.ApplicationStatus;
import com.jobhunter.domain.JobEntity;
import org.springframework.stereotype.Component;

@Component
public class ExternalLinkApplicationProvider implements ApplicationProvider {
    @Override
    public boolean canSubmitProgrammatically(JobEntity job) {
        return false;
    }

    @Override
    public ApplicationEntity executeOrPrepare(ApplicationEntity application, JobEntity job) {
        String sourceCode = job.getSource() == null ? "" : job.getSource().getCode();
        boolean atsStaged = "GREENHOUSE".equalsIgnoreCase(sourceCode) || "LEVER".equalsIgnoreCase(sourceCode);
        application.setStatus(atsStaged ? ApplicationStatus.READY_TO_APPLY : ApplicationStatus.MANUAL_REQUIRED);
        application.setExternalSubmissionRef("URL:" + job.getApplyUrl());
        application.setErrorMessage(null);
        return application;
    }
}
