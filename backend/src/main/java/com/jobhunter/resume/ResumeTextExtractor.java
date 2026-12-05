package com.jobhunter.resume;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;

@Component
public class ResumeTextExtractor {
    public String extractText(String fileName, byte[] content) throws IOException {
        String lower = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) {
            try (PDDocument document = Loader.loadPDF(content)) {
                return normalizePdfText(new PDFTextStripper().getText(document));
            }
        }
        if (lower.endsWith(".docx")) {
            try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(content));
                 XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
                return extractor.getText();
            }
        }
        throw new IllegalArgumentException("Unsupported resume format. Only .pdf and .docx are allowed.");
    }

    String normalizePdfText(String text) {
        return text
                .replace("\u00e2\u0080\u00a2", "•")
                .replace("\u00e2\u20ac\u00a2", "•")
                .replace("\u00e2\u0080\u0093", "–")
                .replace("\u00e2\u20ac\u201c", "–")
                .replace("\u00e2\u0080\u0094", "—")
                .replace("\u00e2\u20ac\u201d", "—");
    }
}
