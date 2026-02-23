package com.military.exam.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class SaveExamRequest {
    
    @NotNull(message = "Exam request is required")
    @Valid
    private ExamGenerationRequest examRequest;
    
    @NotEmpty(message = "Questions list cannot be empty")
    @Valid
    private List<Question> questions;
}

