package com.jobhunter.discovery;

import java.util.List;

public interface JobSourceProvider {
    String getSourceCode();
    List<NormalizedJobDto> fetchJobs(JobSearchQuery query);
}
