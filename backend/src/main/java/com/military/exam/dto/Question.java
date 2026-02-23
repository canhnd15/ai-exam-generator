package com.military.exam.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.Map;

@Data
public class Question {
    
    @JsonProperty("type")
    @NotBlank(message = "Question type is required")
    private String type; // SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, ESSAY
    
    @JsonProperty("question")
    @NotBlank(message = "Question content is required")
    private String question;
    
    @JsonProperty("options")
    private Map<String, String> options; // For SINGLE_CHOICE and MULTIPLE_CHOICE
    
    @JsonProperty("correctAnswer")
    private Object correctAnswer; // String for SINGLE_CHOICE/TRUE_FALSE, Array for MULTIPLE_CHOICE, null for ESSAY
}

