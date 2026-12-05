package com.jobhunter.ai;

import java.util.List;
import java.util.Map;

public interface AiProvider {
    Map<String, Object> extractProfileFromResumeText(String resumeText);
    Map<String, Object> analyzeResume(String resumeText, List<String> detectedSkills);
}
