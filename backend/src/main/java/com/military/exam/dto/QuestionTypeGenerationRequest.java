package com.military.exam.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.List;

@Data
public class QuestionTypeGenerationRequest {
    
    @NotNull(message = "Document ID is required")
    private Long documentId;
    
    @NotBlank(message = "Exam name is required")
    private String examName;
    
    @NotBlank(message = "Question type is required")
    @Pattern(
            regexp = "SINGLE_CHOICE|MULTIPLE_CHOICE|TRUE_FALSE|ESSAY",
            message = "Question type must be one of: SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, ESSAY"
    )
    private String questionType; // SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, ESSAY
    
    @NotNull(message = "Count is required")
    @Min(value = 1, message = "Count must be at least 1")
    private Integer count;
    
    private List<Question> existingQuestions;
}

