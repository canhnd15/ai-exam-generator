package com.military.exam.service;

import com.military.exam.dto.Question;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PdfService {
    
    private final ObjectMapper objectMapper;
    
    public byte[] generateExamPdf(String examName, String examContent) throws IOException {
        // Parse questions from JSON
        List<Question> questions = parseQuestions(examContent);
        
        // Create PDF document
        PDDocument document = new PDDocument();
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        
        float margin = 50;
        float yPosition = PDRectangle.A4.getHeight() - margin;
        float lineHeight = 20;
        float fontSize = 12;
        float titleFontSize = 16;
        
        // Load fonts with Vietnamese support
        PDFont titleFont = loadVietnameseFont(document, true, titleFontSize);
        PDFont normalFont = loadVietnameseFont(document, false, fontSize);
        PDFont boldFont = loadVietnameseFont(document, true, fontSize);
        
        PDPageContentStream contentStream = new PDPageContentStream(document, page);
        
        try {
            // Title
            contentStream.beginText();
            contentStream.setFont(titleFont, titleFontSize);
            contentStream.newLineAtOffset(margin, yPosition);
            contentStream.showText(examName);
            contentStream.endText();
            yPosition -= lineHeight * 2;
            
            // Questions
            for (int i = 0; i < questions.size(); i++) {
                Question q = questions.get(i);
                
                // Check if we need a new page
                if (yPosition < margin + 100) {
                    contentStream.close();
                    page = new PDPage(PDRectangle.A4);
                    document.addPage(page);
                    contentStream = new PDPageContentStream(document, page);
                    yPosition = PDRectangle.A4.getHeight() - margin;
                }
                
                // Question number and type
                String questionHeader = String.format("Câu %d (%s)", i + 1, getVietnameseTypeLabel(q.getType()));
                contentStream.beginText();
                contentStream.setFont(boldFont, fontSize);
                contentStream.newLineAtOffset(margin, yPosition);
                contentStream.showText(questionHeader);
                contentStream.endText();
                yPosition -= lineHeight;
                
                // Question text
                String questionText = q.getQuestion();
                List<String> questionLines = wrapText(questionText, 80);
                for (String line : questionLines) {
                    if (yPosition < margin + 50) {
                        contentStream.close();
                        page = new PDPage(PDRectangle.A4);
                        document.addPage(page);
                        contentStream = new PDPageContentStream(document, page);
                        yPosition = PDRectangle.A4.getHeight() - margin;
                    }
                    contentStream.beginText();
                    contentStream.setFont(normalFont, fontSize);
                    contentStream.newLineAtOffset(margin + 20, yPosition);
                    contentStream.showText(line);
                    contentStream.endText();
                    yPosition -= lineHeight;
                }
                yPosition -= 5;
                
                // Options
                if (q.getOptions() != null && !q.getOptions().isEmpty()) {
                    for (var entry : q.getOptions().entrySet()) {
                        if (yPosition < margin + 50) {
                            contentStream.close();
                            page = new PDPage(PDRectangle.A4);
                            document.addPage(page);
                            contentStream = new PDPageContentStream(document, page);
                            yPosition = PDRectangle.A4.getHeight() - margin;
                        }
                        String optionText = String.format("%s. %s", entry.getKey(), entry.getValue());
                        List<String> optionLines = wrapText(optionText, 75);
                        for (String line : optionLines) {
                            contentStream.beginText();
                            contentStream.setFont(normalFont, fontSize);
                            contentStream.newLineAtOffset(margin + 40, yPosition);
                            contentStream.showText(line);
                            contentStream.endText();
                            yPosition -= lineHeight;
                        }
                    }
                    yPosition -= 5;
                }
                
                // Correct answer
                if (q.getCorrectAnswer() != null) {
                    String answerText;
                    if (q.getCorrectAnswer() instanceof List) {
                        List<?> answerList = (List<?>) q.getCorrectAnswer();
                        answerText = "Đáp án đúng: " + answerList.stream()
                                .map(Object::toString)
                                .collect(Collectors.joining(", "));
                    } else {
                        answerText = "Đáp án đúng: " + q.getCorrectAnswer().toString();
                    }
                    contentStream.beginText();
                    contentStream.setFont(boldFont, fontSize - 1);
                    contentStream.newLineAtOffset(margin + 20, yPosition);
                    contentStream.showText(answerText);
                    contentStream.endText();
                    yPosition -= lineHeight * 1.5f;
                }
                
                yPosition -= lineHeight;
            }
        } finally {
            if (contentStream != null) {
                contentStream.close();
            }
        }
        
        // Save to byte array
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        document.save(baos);
        document.close();
        
        return baos.toByteArray();
    }
    
    private List<Question> parseQuestions(String jsonContent) {
        try {
            String cleanedJson = jsonContent.trim();
            if (cleanedJson.startsWith("```json")) {
                cleanedJson = cleanedJson.substring(7);
            }
            if (cleanedJson.startsWith("```")) {
                cleanedJson = cleanedJson.substring(3);
            }
            if (cleanedJson.endsWith("```")) {
                cleanedJson = cleanedJson.substring(0, cleanedJson.length() - 3);
            }
            cleanedJson = cleanedJson.trim();
            
            return objectMapper.readValue(cleanedJson, new TypeReference<List<Question>>() {});
        } catch (Exception e) {
            log.error("Error parsing questions for PDF: {}", jsonContent, e);
            throw new RuntimeException("Failed to parse exam content", e);
        }
    }
    
    private List<String> wrapText(String text, int maxLength) {
        List<String> lines = new java.util.ArrayList<>();
        String[] words = text.split(" ");
        StringBuilder currentLine = new StringBuilder();
        
        for (String word : words) {
            if (currentLine.length() + word.length() + 1 > maxLength) {
                if (currentLine.length() > 0) {
                    lines.add(currentLine.toString());
                    currentLine = new StringBuilder();
                }
            }
            if (currentLine.length() > 0) {
                currentLine.append(" ");
            }
            currentLine.append(word);
        }
        if (currentLine.length() > 0) {
            lines.add(currentLine.toString());
        }
        
        return lines;
    }
    
    /**
     * Get Vietnamese label for question type
     */
    private String getVietnameseTypeLabel(String type) {
        if (type == null) return type;
        switch (type.toUpperCase()) {
            case "SINGLE_CHOICE":
                return "Trắc nghiệm 1 đáp án";
            case "MULTIPLE_CHOICE":
                return "Trắc nghiệm nhiều đáp án";
            case "TRUE_FALSE":
                return "Đúng/Sai";
            case "ESSAY":
                return "Tự luận";
            default:
                return type;
        }
    }
    
    /**
     * Load a font that supports Vietnamese characters
     * Tries to use system fonts, falls back to Type1 fonts if not available
     */
    private PDFont loadVietnameseFont(PDDocument document, boolean bold, float fontSize) throws IOException {
        // Try to load Vietnamese-capable fonts from system
        String[] fontPaths = {
            // Common system fonts that support Vietnamese
            "/System/Library/Fonts/Supplemental/Arial Unicode.ttf",  // macOS
            "/usr/share/fonts/truetype/dejavu/DejaVuSans" + (bold ? "-Bold" : "") + ".ttf",  // Linux
            "C:/Windows/Fonts/arial" + (bold ? "bd" : "") + ".ttf",  // Windows
            "C:/Windows/Fonts/arialuni.ttf",  // Windows Arial Unicode
        };
        
        // Try to load from system fonts
        for (String fontPath : fontPaths) {
            try {
                java.io.File fontFile = new java.io.File(fontPath);
                if (fontFile.exists()) {
                    return PDType0Font.load(document, fontFile);
                }
            } catch (Exception e) {
                // Continue to next font
                log.debug("Could not load font from {}: {}", fontPath, e.getMessage());
            }
        }
        
        // Try to load from classpath resources
        try {
            String resourcePath = bold ? "/fonts/arial-bold.ttf" : "/fonts/arial.ttf";
            ClassPathResource fontResource = new ClassPathResource(resourcePath);
            if (fontResource.exists()) {
                try (InputStream fontStream = fontResource.getInputStream()) {
                    return PDType0Font.load(document, fontStream);
                }
            }
        } catch (Exception e) {
            log.debug("Could not load font from classpath: {}", e.getMessage());
        }
        
        // Fallback to Type1 fonts (limited Vietnamese support, but better than nothing)
        log.warn("Vietnamese font not found, using Type1 font (may not display all Vietnamese characters correctly)");
        if (bold) {
            return new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        } else {
            return new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        }
    }
}

