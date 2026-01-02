package com.military.exam.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
public class SaveExamRequest {
    
    @Valid
    private ExamGenerationRequest examRequest;
    
    @NotEmpty(message = "Questions list cannot be empty")
    private List<Question> questions;
}

