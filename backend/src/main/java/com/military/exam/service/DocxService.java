package com.military.exam.service;

import com.military.exam.dto.Question;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class DocxService {
    
    private final ObjectMapper objectMapper;
    
    public byte[] generateExamDocx(String examName, String examContent) throws IOException {
        // Parse questions from JSON
        List<Question> questions = parseQuestions(examContent);
        
        // Create DOCX document
        XWPFDocument document = new XWPFDocument();
        
        // Add title
        XWPFParagraph titlePara = document.createParagraph();
        titlePara.setAlignment(ParagraphAlignment.CENTER);
        XWPFRun titleRun = titlePara.createRun();
        titleRun.setText(examName);
        titleRun.setBold(true);
        titleRun.setFontSize(18);
        titleRun.setFontFamily("Arial");
        
        // Add spacing after title
        titlePara.setSpacingAfter(400);
        
        // Add questions
        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            
            // Question number and type
            XWPFParagraph questionHeaderPara = document.createParagraph();
            XWPFRun questionHeaderRun = questionHeaderPara.createRun();
            questionHeaderRun.setText(String.format("Câu %d (%s)", i + 1, getVietnameseTypeLabel(q.getType())));
            questionHeaderRun.setBold(true);
            questionHeaderRun.setFontSize(12);
            questionHeaderRun.setFontFamily("Arial");
            questionHeaderPara.setSpacingAfter(200);
            
            // Question text
            XWPFParagraph questionPara = document.createParagraph();
            questionPara.setIndentationLeft(400); // Indent question text
            XWPFRun questionRun = questionPara.createRun();
            String questionText = q.getQuestion();
            // Replace \n with actual line breaks
            questionText = questionText.replace("\\n", "\n");
            questionRun.setText(questionText);
            questionRun.setFontSize(11);
            questionRun.setFontFamily("Arial");
            questionPara.setSpacingAfter(200);
            
            // Options
            if (q.getOptions() != null && !q.getOptions().isEmpty()) {
                for (var entry : q.getOptions().entrySet()) {
                    XWPFParagraph optionPara = document.createParagraph();
                    optionPara.setIndentationLeft(800); // More indent for options
                    XWPFRun optionRun = optionPara.createRun();
                    String optionText = String.format("%s. %s", entry.getKey(), entry.getValue());
                    optionRun.setText(optionText);
                    optionRun.setFontSize(11);
                    optionRun.setFontFamily("Arial");
                    optionPara.setSpacingAfter(100);
                }
            }
            
            // Correct answer
            if (q.getCorrectAnswer() != null) {
                XWPFParagraph answerPara = document.createParagraph();
                answerPara.setIndentationLeft(400);
                XWPFRun answerRun = answerPara.createRun();
                String answerText;
                if (q.getCorrectAnswer() instanceof List) {
                    List<?> answerList = (List<?>) q.getCorrectAnswer();
                    answerText = "Đáp án đúng: " + String.join(", ", 
                        answerList.stream().map(Object::toString).toList());
                } else {
                    answerText = "Đáp án đúng: " + q.getCorrectAnswer().toString();
                }
                answerRun.setText(answerText);
                answerRun.setBold(true);
                answerRun.setFontSize(11);
                answerRun.setFontFamily("Arial");
                answerRun.setColor("006400"); // Dark green color
                answerPara.setSpacingAfter(400);
            }
            
            // Add spacing between questions
            XWPFParagraph spacingPara = document.createParagraph();
            spacingPara.setSpacingAfter(200);
        }
        
        // Save to byte array
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            document.write(baos);
            baos.flush();
        } finally {
            document.close();
        }
        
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
            log.error("Error parsing questions for DOCX: {}", jsonContent, e);
            throw new RuntimeException("Failed to parse exam content", e);
        }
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
}

