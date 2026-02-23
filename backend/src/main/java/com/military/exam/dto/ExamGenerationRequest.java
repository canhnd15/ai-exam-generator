package com.military.exam.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ExamGenerationRequest {
    
    @NotNull(message = "Document ID is required")
    private Long documentId;
    
    @NotBlank(message = "Exam name is required")
    private String examName;
    
    @NotNull(message = "Total questions is required")
    @Min(value = 1, message = "Total questions must be at least 1")
    private Integer totalQuestions;
    
    @NotNull(message = "Single choice count is required")
    @Min(value = 0, message = "Single choice count cannot be negative")
    private Integer singleChoiceCount;
    
    @NotNull(message = "Multiple choice count is required")
    @Min(value = 0, message = "Multiple choice count cannot be negative")
    private Integer multipleChoiceCount;
    
    @NotNull(message = "True/False count is required")
    @Min(value = 0, message = "True/False count cannot be negative")
    private Integer trueFalseCount;
    
    @NotNull(message = "Essay count is required")
    @Min(value = 0, message = "Essay count cannot be negative")
    private Integer essayCount;

    @AssertTrue(message = "At least one question must be requested")
    public boolean isAtLeastOneQuestionRequested() {
        if (singleChoiceCount == null || multipleChoiceCount == null || trueFalseCount == null || essayCount == null) {
            return true;
        }

        return singleChoiceCount + multipleChoiceCount + trueFalseCount + essayCount > 0;
    }

    @AssertTrue(message = "Total questions must equal the sum of all question type counts")
    public boolean isQuestionCountDistributionValid() {
        if (totalQuestions == null || singleChoiceCount == null || multipleChoiceCount == null || trueFalseCount == null || essayCount == null) {
            return true;
        }

        int totalByType = singleChoiceCount + multipleChoiceCount + trueFalseCount + essayCount;
        return totalQuestions.equals(totalByType);
    }
}
