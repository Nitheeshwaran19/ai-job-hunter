package com.jobhunter.settings;

import com.jobhunter.domain.CandidateProfileEntity;
import com.jobhunter.domain.SearchPreferenceEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.repository.CandidateProfileRepository;
import com.jobhunter.repository.SearchPreferenceRepository;
import com.jobhunter.repository.UserRepository;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {
    private static final String DEFAULT_USER_EMAIL = "local.candidate@example.com";
    private final UserRepository userRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final SearchPreferenceRepository searchPreferenceRepository;

    public SettingsController(UserRepository userRepository,
                              CandidateProfileRepository candidateProfileRepository,
                              SearchPreferenceRepository searchPreferenceRepository) {
        this.userRepository = userRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.searchPreferenceRepository = searchPreferenceRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> getSettings() {
        UserEntity user = userRepository.findByEmail(DEFAULT_USER_EMAIL)
                .orElseThrow(() -> new IllegalStateException("Default candidate user not initialized."));
        CandidateProfileEntity profile = candidateProfileRepository.findByUserId(user.getId()).orElse(null);
        SearchPreferenceEntity preferences = searchPreferenceRepository.findByUserId(user.getId()).orElse(null);
        return ResponseEntity.ok(buildResponse(profile, preferences));
    }

    @PutMapping
    @Transactional
    public ResponseEntity<?> updateSettings(@RequestBody Map<String, Object> body) {
        UserEntity user = userRepository.findByEmail(DEFAULT_USER_EMAIL)
                .orElseThrow(() -> new IllegalStateException("Default candidate user not initialized."));

        CandidateProfileEntity profile = candidateProfileRepository.findByUserId(user.getId())
                .orElseGet(() -> {
                    CandidateProfileEntity candidate = new CandidateProfileEntity();
                    candidate.setUser(user);
                    return candidate;
                });
        if (body.containsKey("currentLocation")) profile.setCurrentLocation(asString(body.get("currentLocation")));
        if (body.containsKey("preferredLocations")) profile.setPreferredLocations(asString(body.get("preferredLocations")));
        if (body.containsKey("remotePreference")) profile.setRemotePreference(asString(body.get("remotePreference")));
        if (body.containsKey("noticePeriodDays")) profile.setNoticePeriodDays(asInteger(body.get("noticePeriodDays")));
        if (body.containsKey("workAuthorization")) profile.setWorkAuthorization(asString(body.get("workAuthorization")));
        if (body.containsKey("sponsorshipRequired")) profile.setSponsorshipRequired(asBoolean(body.get("sponsorshipRequired")));
        if (body.containsKey("relocationWilling")) profile.setRelocationWilling(asBoolean(body.get("relocationWilling")));
        if (body.containsKey("expectedCompensation")) profile.setExpectedCompensation(asString(body.get("expectedCompensation")));
        if (body.get("yearsOfExperience") != null) profile.setYearsOfExperience(new BigDecimal(body.get("yearsOfExperience").toString()));
        profile = candidateProfileRepository.save(profile);

        SearchPreferenceEntity preferences = searchPreferenceRepository.findByUserId(user.getId())
                .orElseGet(() -> {
                    SearchPreferenceEntity preference = new SearchPreferenceEntity();
                    preference.setUser(user);
                    return preference;
                });
        if (body.containsKey("targetRoles")) preferences.setTargetRoles(asString(body.get("targetRoles")));
        if (body.containsKey("requiredSkills")) preferences.setRequiredSkills(asString(body.get("requiredSkills")));
        if (body.containsKey("preferredLocations")) preferences.setPreferredLocations(asString(body.get("preferredLocations")));
        if (body.containsKey("workModes")) preferences.setWorkModes(asString(body.get("workModes")));
        if (body.containsKey("autoApplyMinScore")) preferences.setAutoApplyMinScore(asInt(body.get("autoApplyMinScore"), preferences.getAutoApplyMinScore()));
        if (body.containsKey("reviewMinScore")) preferences.setReviewMinScore(asInt(body.get("reviewMinScore"), preferences.getReviewMinScore()));
        if (body.containsKey("weightSkills")) preferences.setWeightSkills(asInt(body.get("weightSkills"), preferences.getWeightSkills()));
        if (body.containsKey("weightExperience")) preferences.setWeightExperience(asInt(body.get("weightExperience"), preferences.getWeightExperience()));
        if (body.containsKey("weightRole")) preferences.setWeightRole(asInt(body.get("weightRole"), preferences.getWeightRole()));
        if (body.containsKey("weightLocation")) preferences.setWeightLocation(asInt(body.get("weightLocation"), preferences.getWeightLocation()));
        if (body.containsKey("weightEducationDomain")) preferences.setWeightEducationDomain(asInt(body.get("weightEducationDomain"), preferences.getWeightEducationDomain()));

        int weightTotal = preferences.getWeightSkills() + preferences.getWeightExperience()
                + preferences.getWeightRole() + preferences.getWeightLocation()
                + preferences.getWeightEducationDomain();
        if (weightTotal != 100) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Matching weights must total 100.",
                    "weightTotal", weightTotal));
        }
        if (preferences.getReviewMinScore() < 0 || preferences.getReviewMinScore() > 100
                || preferences.getAutoApplyMinScore() < 0
                || preferences.getAutoApplyMinScore() > 100
                || preferences.getReviewMinScore() > preferences.getAutoApplyMinScore()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Thresholds must be between 0 and 100 and reviewMinScore must not exceed autoApplyMinScore."));
        }

        preferences = searchPreferenceRepository.save(preferences);
        return ResponseEntity.ok(buildResponse(profile, preferences));
    }

    private Map<String, Object> buildResponse(CandidateProfileEntity profile,
                                              SearchPreferenceEntity preferences) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("currentLocation", profile == null ? null : profile.getCurrentLocation());
        response.put("preferredLocations", preferences != null && preferences.getPreferredLocations() != null
                ? preferences.getPreferredLocations()
                : profile == null ? null : profile.getPreferredLocations());
        response.put("remotePreference", profile == null ? null : profile.getRemotePreference());
        response.put("noticePeriodDays", profile == null ? null : profile.getNoticePeriodDays());
        response.put("workAuthorization", profile == null ? null : profile.getWorkAuthorization());
        response.put("sponsorshipRequired", profile == null ? null : profile.getSponsorshipRequired());
        response.put("relocationWilling", profile == null ? null : profile.getRelocationWilling());
        response.put("expectedCompensation", profile == null ? null : profile.getExpectedCompensation());
        response.put("yearsOfExperience", profile == null ? null : profile.getYearsOfExperience());
        response.put("targetRoles", preferences == null ? null : preferences.getTargetRoles());
        response.put("requiredSkills", preferences == null ? null : preferences.getRequiredSkills());
        response.put("workModes", preferences == null ? null : preferences.getWorkModes());
        response.put("autoApplyMinScore", preferences == null ? 85 : preferences.getAutoApplyMinScore());
        response.put("reviewMinScore", preferences == null ? 70 : preferences.getReviewMinScore());
        response.put("weightSkills", preferences == null ? 45 : preferences.getWeightSkills());
        response.put("weightExperience", preferences == null ? 25 : preferences.getWeightExperience());
        response.put("weightRole", preferences == null ? 10 : preferences.getWeightRole());
        response.put("weightLocation", preferences == null ? 10 : preferences.getWeightLocation());
        response.put("weightEducationDomain", preferences == null ? 10 : preferences.getWeightEducationDomain());
        return response;
    }

    private String asString(Object value) {
        return value == null ? null : value.toString().trim();
    }

    private Integer asInteger(Object value) {
        if (value == null || value.toString().isBlank()) return null;
        return Integer.valueOf(value.toString().trim());
    }

    private int asInt(Object value, int fallback) {
        if (value == null || value.toString().isBlank()) return fallback;
        return Integer.parseInt(value.toString().trim());
    }

    private Boolean asBoolean(Object value) {
        if (value == null || value.toString().isBlank()) return null;
        return Boolean.parseBoolean(value.toString().trim());
    }
}
