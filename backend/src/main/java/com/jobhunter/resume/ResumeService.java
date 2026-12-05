package com.jobhunter.resume;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.ai.LocalAiProvider;
import com.jobhunter.domain.CandidateProfileEntity;
import com.jobhunter.domain.ResumeEntity;
import com.jobhunter.domain.SearchPreferenceEntity;
import com.jobhunter.domain.SkillEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.repository.CandidateProfileRepository;
import com.jobhunter.repository.ResumeRepository;
import com.jobhunter.repository.SearchPreferenceRepository;
import com.jobhunter.repository.SkillRepository;
import com.jobhunter.repository.UserRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ResumeService {
    private static final String DEFAULT_USER_EMAIL = "local.candidate@example.com";
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".pdf", ".docx");

    private final UserRepository userRepository;
    private final ResumeRepository resumeRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final SkillRepository skillRepository;
    private final SearchPreferenceRepository searchPreferenceRepository;
    private final ResumeTextExtractor resumeTextExtractor;
    private final LocalAiProvider localAiProvider;
    private final ObjectMapper objectMapper;

    public ResumeService(UserRepository userRepository, ResumeRepository resumeRepository,
                         CandidateProfileRepository candidateProfileRepository, SkillRepository skillRepository,
                         SearchPreferenceRepository searchPreferenceRepository, ResumeTextExtractor resumeTextExtractor,
                         LocalAiProvider localAiProvider, ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.resumeRepository = resumeRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.skillRepository = skillRepository;
        this.searchPreferenceRepository = searchPreferenceRepository;
        this.resumeTextExtractor = resumeTextExtractor;
        this.localAiProvider = localAiProvider;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Map<String, Object> uploadAndProcessMasterResume(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Uploaded resume file must not be empty.");
        if (file.getSize() > MAX_FILE_BYTES) throw new IllegalArgumentException("Resume file exceeds maximum allowed size of 10MB.");
        String originalName = file.getOriginalFilename() == null ? "resume" : file.getOriginalFilename().trim();
        String lowerName = originalName.toLowerCase(Locale.ROOT);
        if (ALLOWED_EXTENSIONS.stream().noneMatch(lowerName::endsWith)) {
            throw new IllegalArgumentException("Only PDF (.pdf) and Word (.docx) resumes are supported.");
        }

        String extractedText = resumeTextExtractor.extractText(originalName, file.getBytes());
        if (extractedText == null || extractedText.isBlank()) {
            throw new IllegalArgumentException("Could not extract readable text from the uploaded resume.");
        }
        UserEntity user = userRepository.findByEmail(DEFAULT_USER_EMAIL)
                .orElseThrow(() -> new IllegalStateException("Default candidate user not initialized."));
        List<String> detectedSkills = localAiProvider.detectSkills(extractedText);
        for (String skillName : detectedSkills) {
            skillRepository.findByNameIgnoreCase(skillName).orElseGet(() -> {
                SkillEntity skill = new SkillEntity();
                skill.setName(skillName);
                skill.setCategory("TECHNICAL");
                return skillRepository.save(skill);
            });
        }

        Map<String, Object> profileData = localAiProvider.extractProfileFromResumeText(extractedText);
        Map<String, Object> analysisData = localAiProvider.analyzeResume(extractedText, detectedSkills);

        ResumeEntity resume = new ResumeEntity();
        resume.setUser(user);
        resume.setFileName(originalName);
        resume.setContentType(file.getContentType() == null ? "application/octet-stream" : file.getContentType());
        resume.setFileSizeBytes(file.getSize());
        resume.setRawText(extractedText);
        resume.setAnalysisJson(toJson(analysisData));
        resume.setMaster(true);
        ResumeEntity savedResume = resumeRepository.save(resume);

        CandidateProfileEntity profile = candidateProfileRepository.findByUserId(user.getId())
                .orElseGet(() -> { CandidateProfileEntity p = new CandidateProfileEntity(); p.setUser(user); return p; });
        profile.setHeadline((String) profileData.get("headline"));
        profile.setSummary((String) profileData.get("summary"));
        if (profileData.get("yearsOfExperience") instanceof BigDecimal years) profile.setYearsOfExperience(years);
        @SuppressWarnings("unchecked")
        List<String> locations = (List<String>) profileData.getOrDefault("locations", List.of());
        if (!locations.isEmpty()) {
            if (profile.getCurrentLocation() == null || profile.getCurrentLocation().isBlank()) profile.setCurrentLocation(locations.getFirst());
            if (profile.getPreferredLocations() == null || profile.getPreferredLocations().isBlank()) {
                profile.setPreferredLocations(String.join(", ", locations));
            }
        }
        profile.setStructuredJson(toJson(profileData));
        CandidateProfileEntity savedProfile = candidateProfileRepository.save(profile);

        SearchPreferenceEntity prefs = searchPreferenceRepository.findByUserId(user.getId())
                .orElseGet(() -> { SearchPreferenceEntity p = new SearchPreferenceEntity(); p.setUser(user); return p; });
        @SuppressWarnings("unchecked")
        List<String> roles = (List<String>) profileData.getOrDefault("preferredRoles", List.of("Software Engineer"));
        if (prefs.getTargetRoles() == null || prefs.getTargetRoles().isBlank()) prefs.setTargetRoles(String.join(", ", roles));
        if (prefs.getRequiredSkills() == null || prefs.getRequiredSkills().isBlank()) prefs.setRequiredSkills(String.join(", ", detectedSkills));
        searchPreferenceRepository.save(prefs);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("resumeId", savedResume.getId());
        response.put("fileName", savedResume.getFileName());
        response.put("fileSizeBytes", savedResume.getFileSizeBytes());
        response.put("extractedTextPreview", extractedText.substring(0, Math.min(500, extractedText.length())));
        response.put("candidateProfileId", savedProfile.getId());
        response.put("profile", profileData);
        response.put("analysis", analysisData);
        return response;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMasterResume() {
        UserEntity user = userRepository.findByEmail(DEFAULT_USER_EMAIL)
                .orElseThrow(() -> new IllegalStateException("Default candidate user not initialized."));
        return resumeRepository.findFirstByUserIdAndMasterTrueOrderByCreatedAtDesc(user.getId())
                .map(resume -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", resume.getId());
                    map.put("fileName", resume.getFileName());
                    map.put("contentType", resume.getContentType());
                    map.put("fileSizeBytes", resume.getFileSizeBytes());
                    map.put("rawText", resume.getRawText());
                    map.put("analysisJson", resume.getAnalysisJson());
                    map.put("createdAt", resume.getCreatedAt());
                    return map;
                }).orElse(Map.of("found", false));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCandidateProfile() {
        UserEntity user = userRepository.findByEmail(DEFAULT_USER_EMAIL)
                .orElseThrow(() -> new IllegalStateException("Default candidate user not initialized."));
        return candidateProfileRepository.findByUserId(user.getId())
                .map(profile -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", profile.getId());
                    map.put("headline", profile.getHeadline());
                    map.put("summary", profile.getSummary());
                    map.put("yearsOfExperience", profile.getYearsOfExperience());
                    map.put("currentLocation", profile.getCurrentLocation());
                    map.put("preferredLocations", profile.getPreferredLocations());
                    map.put("remotePreference", profile.getRemotePreference());
                    map.put("noticePeriodDays", profile.getNoticePeriodDays());
                    map.put("currentCompensation", profile.getCurrentCompensation());
                    map.put("expectedCompensation", profile.getExpectedCompensation());
                    map.put("workAuthorization", profile.getWorkAuthorization());
                    map.put("sponsorshipRequired", profile.getSponsorshipRequired());
                    map.put("relocationWilling", profile.getRelocationWilling());
                    map.put("structuredJson", profile.getStructuredJson());
                    map.put("updatedAt", profile.getUpdatedAt());
                    return map;
                }).orElse(Map.of("found", false));
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize JSON", exception);
        }
    }
}
