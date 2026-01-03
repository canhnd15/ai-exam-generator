package com.military.exam.controller;

import com.military.exam.dto.ExamGenerationRequest;
import com.military.exam.dto.Question;
import com.military.exam.dto.QuestionTypeGenerationRequest;
import com.military.exam.dto.SaveExamRequest;
import com.military.exam.entity.Exam;
import com.military.exam.service.DocxService;
import com.military.exam.service.ExamService;
import com.military.exam.service.PdfService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/exams")
@RequiredArgsConstructor
@Slf4j
@CrossOrigin(origins = "http://localhost:3000")
public class ExamController {
    
    private final ExamService examService;
    private final PdfService pdfService;
    private final DocxService docxService;
    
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
    
    @PostMapping("/generate-question-type")
    public ResponseEntity<?> generateQuestionType(@Valid @RequestBody QuestionTypeGenerationRequest request) {
        try {
            List<Question> questions = examService.generateQuestionsForType(
                request.getDocumentId(),
                request.getExamName(),
                request.getQuestionType(),
                request.getCount(),
                request.getExistingQuestions() != null ? request.getExistingQuestions() : new java.util.ArrayList<>()
            );
            return ResponseEntity.ok(questions);
        } catch (Exception e) {
            log.error("Error generating questions for type: {}", request.getQuestionType(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error generating questions: " + e.getMessage());
        }
    }
    
    @PostMapping("/save-exam")
    public ResponseEntity<?> saveExam(@Valid @RequestBody SaveExamRequest saveRequest) {
        try {
            Exam exam = examService.saveExamWithQuestions(saveRequest.getExamRequest(), saveRequest.getQuestions());
            return ResponseEntity.status(HttpStatus.CREATED).body(exam);
        } catch (Exception e) {
            log.error("Error saving exam", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error saving exam: " + e.getMessage());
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
    
    @GetMapping("/{id}/download/pdf")
    public ResponseEntity<byte[]> downloadExamPdf(@PathVariable Long id) {
        try {
            Exam exam = examService.getExamById(id);
            
            if (exam.getExamContent() == null || exam.getExamContent().isEmpty()) {
                log.error("Exam content is empty for exam ID: {}", id);
                return ResponseEntity.badRequest().build();
            }
            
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
            log.error("Error downloading PDF for exam ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            log.error("Error generating PDF for exam ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    @GetMapping("/{id}/download/docx")
    public ResponseEntity<byte[]> downloadExamDocx(@PathVariable Long id) {
        try {
            Exam exam = examService.getExamById(id);
            
            if (exam.getExamContent() == null || exam.getExamContent().isEmpty()) {
                log.error("Exam content is empty for exam ID: {}", id);
                return ResponseEntity.badRequest().build();
            }
            
            byte[] docxBytes = docxService.generateExamDocx(
                exam.getExamName(), 
                exam.getExamContent()
            );
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
            headers.setContentDispositionFormData("attachment", 
                exam.getExamName().replaceAll("[^a-zA-Z0-9]", "_") + ".docx");
            headers.setContentLength(docxBytes.length);
            
            return new ResponseEntity<>(docxBytes, headers, HttpStatus.OK);
        } catch (RuntimeException e) {
            log.error("Error downloading DOCX for exam ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            log.error("Error generating DOCX for exam ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
}

