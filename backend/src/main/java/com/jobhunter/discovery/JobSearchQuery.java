package com.jobhunter.discovery;

import java.util.List;

public record JobSearchQuery(List<String> targetRoles, List<String> skills, List<String> locations) {}
