package com.jobhunter.resume;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ResumeTextExtractorTests {
    @Test
    void normalizesCommonPdfBulletAndDashMojibake() {
        ResumeTextExtractor extractor = new ResumeTextExtractor();

        String text = extractor.normalizePdfText(
                "\u00e2\u0080\u00a2 Built service \u00e2\u0080\u0093 deployed\u00e2\u0080\u0094");

        assertEquals("• Built service – deployed—", text);
    }
}
