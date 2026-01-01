package com.military.exam.controller;

import com.military.exam.dto.ExamGenerationRequest;
import com.military.exam.entity.Exam;
import com.military.exam.service.ExamService;
import com.military.exam.service.PdfService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/exams")
@RequiredArgsConstructor
@CrossOrigin(origins = "http://localhost:3000")
public class ExamController {
    
    private final ExamService examService;
    private final PdfService pdfService;
    
    @PostMapping("/generate")
    public ResponseEntity<?> generateExam(@Valid @RequestBody ExamGenerationRequest request) {
        try {
            Exam exam = examService.generateExam(request);
            return ResponseEntity.status(HttpStatus.CREATED).body(exam);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error generating exam: " + e.getMessage());
        }
    }
    
    @GetMapping
    public ResponseEntity<List<Exam>> getAllExams() {
        List<Exam> exams = examService.getAllExams();
        return ResponseEntity.ok(exams);
    }
    
    @GetMapping("/{id}")
    public ResponseEntity<Exam> getExamById(@PathVariable Long id) {
        try {
            Exam exam = examService.getExamById(id);
            return ResponseEntity.ok(exam);
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
    
    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadExamPdf(@PathVariable Long id) {
        try {
            Exam exam = examService.getExamById(id);
            byte[] pdfBytes = pdfService.generateExamPdf(
                exam.getExamName(), 
                exam.getExamContent()
            );
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDispositionFormData("attachment", 
                exam.getExamName().replaceAll("[^a-zA-Z0-9]", "_") + ".pdf");
            headers.setContentLength(pdfBytes.length);
            
            return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
}

