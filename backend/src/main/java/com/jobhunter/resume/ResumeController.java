package com.jobhunter.resume;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class ResumeController {
    private final ResumeService resumeService;

    public ResumeController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    @PostMapping(value = "/resumes/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadMasterResume(@RequestParam("file") MultipartFile file) throws java.io.IOException {
        return ResponseEntity.status(HttpStatus.CREATED).body(resumeService.uploadAndProcessMasterResume(file));
    }

    @GetMapping("/resumes/master")
    public ResponseEntity<?> getMasterResume() {
        return ResponseEntity.ok(resumeService.getMasterResume());
    }

    @PostMapping("/resumes/master/analyze")
    public ResponseEntity<?> reanalyzeMasterResume() {
        return ResponseEntity.ok(resumeService.reanalyzeMasterResume());
    }

    @GetMapping("/profile")
    public ResponseEntity<?> getProfile() {
        return ResponseEntity.ok(resumeService.getCandidateProfile());
    }
}
