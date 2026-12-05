package com.jobhunter.application;

import com.jobhunter.domain.ApplicationEntity;
import com.jobhunter.domain.JobEntity;

public interface ApplicationProvider {
    boolean canSubmitProgrammatically(JobEntity job);
    ApplicationEntity executeOrPrepare(ApplicationEntity application, JobEntity job);
}
