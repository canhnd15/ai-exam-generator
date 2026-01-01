package com.military.exam.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "exams")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Exam {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(nullable = false)
    private String examName;
    
    @ManyToOne
    @JoinColumn(name = "document_id", nullable = false)
    private DocumentEntity document;
    
    @Column(nullable = false)
    private Integer totalQuestions;
    
    @Column(nullable = false)
    private Integer singleChoiceCount;
    
    @Column(nullable = false)
    private Integer multipleChoiceCount;
    
    @Column(nullable = false)
    private Integer trueFalseCount;
    
    @Column(nullable = false)
    private Integer essayCount;
    
    @Column(columnDefinition = "TEXT")
    private String examContent; // JSON string of questions
    
    @Column(nullable = false)
    private LocalDateTime createdAt;
    
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}

