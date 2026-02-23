package com.military.exam.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.military.exam.dto.ExamGenerationRequest;
import com.military.exam.dto.Question;
import com.military.exam.entity.DocumentEntity;
import com.military.exam.entity.Exam;
import com.military.exam.repository.DocumentRepository;
import com.military.exam.repository.ExamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StreamUtils;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExamService {
    
    private final ExamRepository examRepository;
    private final DocumentRepository documentRepository;
    private final VectorStore vectorStore;
    private final ChatClient chatClient;
    private final ObjectMapper objectMapper;
    
    @Value("${app.prompt.template-path:prompts/exam-generation-prompt.txt}")
    private String promptTemplatePath;
    
    @Value("${app.prompt.template-by-type-path:prompts/exam-generation-prompt-by-type.txt}")
    private String promptTemplateByTypePath;
    
    private String promptTemplate;
    private String promptTemplateByType;
    
    @PostConstruct
    public void init() {
        try {
            ClassPathResource resource = new ClassPathResource(promptTemplatePath);
            promptTemplate = StreamUtils.copyToString(
                resource.getInputStream(),
                StandardCharsets.UTF_8
            );
            log.info("Loaded prompt template from: {} ({} bytes)", promptTemplatePath, promptTemplate.length());
        } catch (Exception e) {
            log.error("Failed to load prompt template from: {}, using default", promptTemplatePath, e);
            promptTemplate = getDefaultPromptTemplate();
        }
        
        try {
            ClassPathResource resource = new ClassPathResource(promptTemplateByTypePath);
            promptTemplateByType = StreamUtils.copyToString(
                resource.getInputStream(),
                StandardCharsets.UTF_8
            );
            log.info("Loaded type-specific prompt template from: {} ({} bytes)", promptTemplateByTypePath, promptTemplateByType.length());
        } catch (Exception e) {
            log.error("Failed to load type-specific prompt template from: {}, using default", promptTemplateByTypePath, e);
            promptTemplateByType = getDefaultPromptTemplateByType();
        }
    }
    
    /**
     * Fallback default prompt if file cannot be loaded
     */
    private String getDefaultPromptTemplate() {
        return """
            You are a military academy instructor. Your task is to create an exam based on the provided content.
            
            IMPORTANT REQUIREMENTS:
            - ALL questions MUST be created based on the document content provided in the DOCUMENT CONTENT section
            - DO NOT create questions outside the document content
            - All questions and answers must be in Vietnamese with only the first letter of each sentence capitalized
            
            EXAM INFORMATION:
            - Exam name: {examName}
            - Total questions: {totalQuestions}
            - Single choice questions: {singleChoiceCount}
            - Multiple choice questions: {multipleChoiceCount}
            - True/False questions: {trueFalseCount}
            - Essay questions: {essayCount}
            
            CONSTRAINTS AND OUTPUT FORMAT:
            Return a JSON array with questions. Each question has the structure:
            - type: "SINGLE_CHOICE", "MULTIPLE_CHOICE", "TRUE_FALSE", or "ESSAY"
            - The total count of questions of types SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, or ESSAY must equal the total number of questions
            - question: Question content (in Vietnamese)
            - No explanation needed
            - options: For SINGLE_CHOICE there is only one answer and MULTIPLE_CHOICE has 2 or more answers, answers are an object with keys A, B, C, D, E...
            - correctAnswer: For SINGLE_CHOICE a string (e.g., "A"), for MULTIPLE_CHOICE an array (e.g., ["A", "B", "C"]), for TRUE_FALSE "TRUE" or "FALSE", for ESSAY this field is not present
            
            FORMAT:
            [
              {{
                "type": "SINGLE_CHOICE",
                "question": "...",
                "options": {{
                  "A": "...",
                  "B": "...",
                  "C": "...",
                  "D": "..."
                }},
                "correctAnswer": "A"
              }}
            ]
            
            DOCUMENT CONTENT:
            {context}
            
            Create the exam according to the requirements above and return only JSON in the correct format above.
            """;
    }
    
    @Transactional
    public Exam generateExam(ExamGenerationRequest request) {
        validateExamRequestCounts(request);

        // Get document
        DocumentEntity document = documentRepository.findById(request.getDocumentId())
                .orElseThrow(() -> new RuntimeException("Document not found with id: " + request.getDocumentId()));
        
        // Retrieve document chunks
        String context = retrieveDocumentContext(document);
        
        // Generate questions using hybrid approach (by type)
        List<Question> allQuestions = generateExamByType(request, context);
        
        // Validate final counts
        validateQuestionCounts(allQuestions, request);
        
        // Convert to JSON
        String finalExamContent;
        try {
            finalExamContent = objectMapper.writeValueAsString(allQuestions);
        } catch (JsonProcessingException e) {
            log.error("Failed to convert questions to JSON", e);
            throw new RuntimeException("Failed to serialize questions to JSON", e);
        }
        
        // Save exam
        Exam exam = new Exam();
        exam.setExamName(request.getExamName());
        exam.setDocument(document);
        exam.setTotalQuestions(request.getTotalQuestions());
        exam.setSingleChoiceCount(request.getSingleChoiceCount());
        exam.setMultipleChoiceCount(request.getMultipleChoiceCount());
        exam.setTrueFalseCount(request.getTrueFalseCount());
        exam.setEssayCount(request.getEssayCount());
        exam.setExamContent(finalExamContent);
        
        return examRepository.save(exam);
    }
    
    /**
     * Save exam with pre-generated questions (without regenerating)
     */
    @Transactional
    public Exam saveExamWithQuestions(ExamGenerationRequest request, List<Question> questions) {
        validateExamRequestCounts(request);

        // Convert to JSON
        String finalExamContent;
        try {
            finalExamContent = objectMapper.writeValueAsString(questions);
        } catch (JsonProcessingException e) {
            log.error("Failed to convert questions to JSON", e);
            throw new RuntimeException("Failed to serialize questions to JSON", e);
        }
        
        // Get document
        DocumentEntity document = documentRepository.findById(request.getDocumentId())
                .orElseThrow(() -> new RuntimeException("Document not found with id: " + request.getDocumentId()));
        
        // Save exam
        Exam exam = new Exam();
        exam.setExamName(request.getExamName());
        exam.setDocument(document);
        exam.setTotalQuestions(request.getTotalQuestions());
        exam.setSingleChoiceCount(request.getSingleChoiceCount());
        exam.setMultipleChoiceCount(request.getMultipleChoiceCount());
        exam.setTrueFalseCount(request.getTrueFalseCount());
        exam.setEssayCount(request.getEssayCount());
        exam.setExamContent(finalExamContent);
        
        return examRepository.save(exam);
    }
    
    /**
     * Generate questions for a single question type
     * Used for progressive rendering - frontend calls this for each type sequentially
     */
    public List<Question> generateQuestionsForType(
            Long documentId,
            String examName,
            String questionType,
            int count,
            List<Question> existingQuestions) {
        
        // Get document
        DocumentEntity document = documentRepository.findById(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found with id: " + documentId));
        
        // Retrieve document chunks
        String context = retrieveDocumentContext(document);
        
        // Generate questions for the specified type
        List<Question> questions = generateQuestionsOfType(
            questionType,
            count,
            examName,
            context,
            existingQuestions != null ? existingQuestions : new ArrayList<>()
        );
        
        return questions;
    }
    
    /**
     * Hybrid approach: Generate questions by type separately
     * This ensures exact counts and better control
     */
    private List<Question> generateExamByType(
            ExamGenerationRequest request,
            String context) {
        
        List<Question> allQuestions = new ArrayList<>();
        List<Question> existingQuestions = new ArrayList<>();
        
        // Generate single choice questions
        if (request.getSingleChoiceCount() > 0) {
            log.info("Generating {} SINGLE_CHOICE questions", request.getSingleChoiceCount());
            List<Question> singleQuestions = generateQuestionsOfType(
                "SINGLE_CHOICE",
                request.getSingleChoiceCount(),
                request.getExamName(),
                context,
                existingQuestions
            );
            allQuestions.addAll(singleQuestions);
            existingQuestions.addAll(singleQuestions);
            log.info("Generated {} SINGLE_CHOICE questions", singleQuestions.size());
        }
        
        // Generate multiple choice questions
        if (request.getMultipleChoiceCount() > 0) {
            log.info("Generating {} MULTIPLE_CHOICE questions", request.getMultipleChoiceCount());
            List<Question> multipleQuestions = generateQuestionsOfType(
                "MULTIPLE_CHOICE",
                request.getMultipleChoiceCount(),
                request.getExamName(),
                context,
                existingQuestions
            );
            allQuestions.addAll(multipleQuestions);
            existingQuestions.addAll(multipleQuestions);
            log.info("Generated {} MULTIPLE_CHOICE questions", multipleQuestions.size());
        }
        
        // Generate true/false questions
        if (request.getTrueFalseCount() > 0) {
            log.info("Generating {} TRUE_FALSE questions", request.getTrueFalseCount());
            List<Question> trueFalseQuestions = generateQuestionsOfType(
                "TRUE_FALSE",
                request.getTrueFalseCount(),
                request.getExamName(),
                context,
                existingQuestions
            );
            allQuestions.addAll(trueFalseQuestions);
            existingQuestions.addAll(trueFalseQuestions);
            log.info("Generated {} TRUE_FALSE questions", trueFalseQuestions.size());
        }
        
        // Generate essay questions
        if (request.getEssayCount() > 0) {
            log.info("Generating {} ESSAY questions", request.getEssayCount());
            List<Question> essayQuestions = generateQuestionsOfType(
                "ESSAY",
                request.getEssayCount(),
                request.getExamName(),
                context,
                existingQuestions
            );
            allQuestions.addAll(essayQuestions);
            existingQuestions.addAll(essayQuestions);
            log.info("Generated {} ESSAY questions", essayQuestions.size());
        }
        
        return allQuestions;
    }
    
    /**
     * Generates questions of a specific type
     */
    private List<Question> generateQuestionsOfType(
            String questionType,
            int count,
            String examName,
            String context,
            List<Question> existingQuestions) {
        
        int maxRetries = 3;
        List<Question> questions = new ArrayList<>();
        
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                // Build type-specific prompt
                String prompt = buildTypeSpecificPrompt(
                    questionType,
                    count,
                    examName,
                    context,
                    existingQuestions
                );
                
                // Call LLM
                String aiResponse = chatClient.prompt()
                    .user(prompt)
                    .call()
                    .content();
                
                log.debug("AI Response for {} (attempt {}): {}", questionType, attempt, aiResponse);
                
                // Parse questions
                questions = parseQuestions(aiResponse);
                
                // Filter to only the requested type
                questions = questions.stream()
                    .filter(q -> questionType.equals(q.getType()))
                    .collect(Collectors.toList());
                
                // Validate count
                if (questions.size() == count) {
                    log.info("Successfully generated {} {} questions on attempt {}", count, questionType, attempt);
                    break;
                } else if (questions.size() > count) {
                    // Trim excess
                    log.warn("Generated {} {} questions, expected {}. Trimming excess.", 
                        questions.size(), questionType, count);
                    questions = questions.subList(0, count);
                    break;
                } else {
                    // Need more questions
                    log.warn("Generated only {} {} questions, expected {}. Attempt {}/{}", 
                        questions.size(), questionType, count, attempt, maxRetries);
                    
                    if (attempt < maxRetries) {
                        // Retry with stricter prompt
                        int stillNeeded = count - questions.size();
                        List<Question> additionalQuestions = generateQuestionsOfTypeOneByOne(
                            questionType,
                            stillNeeded,
                            examName,
                            context,
                            existingQuestions,
                            questions
                        );
                        questions.addAll(additionalQuestions);
                        
                        if (questions.size() >= count) {
                            questions = questions.subList(0, count);
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                log.error("Error generating {} questions (attempt {}): {}", questionType, attempt, e.getMessage(), e);
                if (attempt == maxRetries) {
                    throw new RuntimeException("Failed to generate " + count + " " + questionType + " questions after " + maxRetries + " attempts", e);
                }
            }
        }
        
        // Final validation and adjustment
        if (questions.size() < count) {
            log.warn("Only generated {} {} questions, expected {}. Generating remaining one-by-one.", 
                questions.size(), questionType, count);
            
            int stillNeeded = count - questions.size();
            List<Question> additionalQuestions = generateQuestionsOfTypeOneByOne(
                questionType,
                stillNeeded,
                examName,
                context,
                existingQuestions,
                questions
            );
            questions.addAll(additionalQuestions);
        }
        
        // Final trim if still too many
        if (questions.size() > count) {
            questions = questions.subList(0, count);
        }
        
        return questions;
    }
    
    /**
     * Fallback: Generate questions one-by-one if batch generation fails
     */
    private List<Question> generateQuestionsOfTypeOneByOne(
            String questionType,
            int count,
            String examName,
            String context,
            List<Question> existingQuestions,
            List<Question> currentQuestions) {
        
        List<Question> additionalQuestions = new ArrayList<>();
        
        for (int i = 0; i < count; i++) {
            try {
                String prompt = buildTypeSpecificPrompt(
                    questionType,
                    1, // Generate one at a time
                    examName,
                    context,
                    combineQuestions(existingQuestions, currentQuestions, additionalQuestions)
                );
                
                String aiResponse = chatClient.prompt()
                    .user(prompt)
                    .call()
                    .content();
                
                List<Question> parsed = parseQuestions(aiResponse);
                Question newQuestion = parsed.stream()
                    .filter(q -> questionType.equals(q.getType()))
                    .findFirst()
                    .orElse(null);
                
                if (newQuestion != null) {
                    additionalQuestions.add(newQuestion);
                    log.debug("Generated {} question {}/{}", questionType, i + 1, count);
                } else {
                    log.warn("Failed to generate {} question {}/{}", questionType, i + 1, count);
                }
            } catch (Exception e) {
                log.error("Error generating {} question {}/{}: {}", questionType, i + 1, count, e.getMessage());
            }
        }
        
        return additionalQuestions;
    }
    
    /**
     * Combines multiple question lists
     */
    @SafeVarargs
    private List<Question> combineQuestions(List<Question>... questionLists) {
        List<Question> combined = new ArrayList<>();
        for (List<Question> list : questionLists) {
            if (list != null) {
                combined.addAll(list);
            }
        }
        return combined;
    }
    
    /**
     * Retrieves document context from vector store
     */
    private String retrieveDocumentContext(DocumentEntity document) {
        String searchQuery = "Nội dung tài liệu";
        List<Document> relevantDocs = vectorStore.similaritySearch(
            SearchRequest.builder()
                .query(searchQuery)
                .topK(200)
                .similarityThreshold(0.3)
                .build()
        );
        
        String documentIdStr = document.getId().toString();
        List<Document> documentChunks = relevantDocs.stream()
            .filter(doc -> documentIdStr.equals(doc.getMetadata().get("documentId")))
            .limit(30)
            .collect(Collectors.toList());
        
        if (documentChunks.isEmpty()) {
            log.warn("No chunks found for document {} with threshold 0.3, trying lower threshold", documentIdStr);
            relevantDocs = vectorStore.similaritySearch(
                SearchRequest.builder()
                    .query(searchQuery)
                    .topK(500)
                    .similarityThreshold(0.0)
                    .build()
            );
            documentChunks = relevantDocs.stream()
                .filter(doc -> documentIdStr.equals(doc.getMetadata().get("documentId")))
                .limit(30)
                .collect(Collectors.toList());
            
            if (documentChunks.isEmpty()) {
                log.error("No chunks found for document {} even with threshold 0.0", documentIdStr);
                throw new RuntimeException("No document chunks found in vector store for document: " + documentIdStr);
            }
        }
        
        return documentChunks.stream()
            .map(Document::getText)
            .collect(Collectors.joining("\n\n"));
    }
    
    private void validateExamRequestCounts(ExamGenerationRequest request) {
        int total = request.getSingleChoiceCount()
                + request.getMultipleChoiceCount()
                + request.getTrueFalseCount()
                + request.getEssayCount();

        if (total != request.getTotalQuestions()) {
            throw new IllegalArgumentException(
                    "Tổng số câu hỏi từng loại (" + total + ") không khớp với tổng số câu hỏi ("
                            + request.getTotalQuestions() + ")"
            );
        }

        if (total <= 0) {
            throw new IllegalArgumentException("Phải yêu cầu ít nhất 1 câu hỏi");
        }
    }

    /**
     * Validates question counts match the request
     */
    private void validateQuestionCounts(List<Question> questions, ExamGenerationRequest request) {
        long singleChoiceCount = questions.stream().filter(q -> "SINGLE_CHOICE".equals(q.getType())).count();
        long multipleChoiceCount = questions.stream().filter(q -> "MULTIPLE_CHOICE".equals(q.getType())).count();
        long trueFalseCount = questions.stream().filter(q -> "TRUE_FALSE".equals(q.getType())).count();
        long essayCount = questions.stream().filter(q -> "ESSAY".equals(q.getType())).count();
        
        boolean isValid = questions.size() == request.getTotalQuestions() &&
            singleChoiceCount == request.getSingleChoiceCount() &&
            multipleChoiceCount == request.getMultipleChoiceCount() &&
            trueFalseCount == request.getTrueFalseCount() &&
            essayCount == request.getEssayCount();
        
        if (isValid) {
            log.info("✅ Question counts validated successfully: total={}, single={}, multiple={}, trueFalse={}, essay={}",
                questions.size(), singleChoiceCount, multipleChoiceCount, trueFalseCount, essayCount);
        } else {
            log.warn("⚠️ Question counts mismatch - Expected: total={}, single={}, multiple={}, trueFalse={}, essay={}. " +
                    "Got: total={}, single={}, multiple={}, trueFalse={}, essay={}",
                request.getTotalQuestions(), request.getSingleChoiceCount(), request.getMultipleChoiceCount(),
                request.getTrueFalseCount(), request.getEssayCount(),
                questions.size(), singleChoiceCount, multipleChoiceCount, trueFalseCount, essayCount);
        }
    }
    
    private String buildPrompt(ExamGenerationRequest request, String context) {
        PromptTemplate promptTemplate = new PromptTemplate(this.promptTemplate);
        return promptTemplate.render(
            Map.of(
                "examName", request.getExamName(),
                "totalQuestions", request.getTotalQuestions(),
                "singleChoiceCount", request.getSingleChoiceCount(),
                "multipleChoiceCount", request.getMultipleChoiceCount(),
                "trueFalseCount", request.getTrueFalseCount(),
                "essayCount", request.getEssayCount(),
                "context", context
            )
        );
    }
    
    /**
     * Builds a type-specific prompt for generating questions of a single type
     */
    private String buildTypeSpecificPrompt(
            String questionType,
            int count,
            String examName,
            String context,
            List<Question> existingQuestions) {
        
        PromptTemplate template = new PromptTemplate(this.promptTemplateByType);
        
        // Format existing questions as JSON string
        String existingQuestionsJson = "Không có câu hỏi nào đã tạo trước đó.";
        if (!existingQuestions.isEmpty()) {
            try {
                existingQuestionsJson = objectMapper.writeValueAsString(existingQuestions);
            } catch (JsonProcessingException e) {
                log.warn("Failed to serialize existing questions to JSON", e);
                existingQuestionsJson = existingQuestions.stream()
                    .map(q -> q.getQuestion())
                    .collect(Collectors.joining("\n"));
            }
        }
        
        // Get type-specific rules and JSON format
        String typeSpecificRules = getTypeSpecificRules(questionType);
        String jsonFormat = getJsonFormatForType(questionType);
        
        return template.render(
            Map.of(
                "questionType", questionType,
                "count", count,
                "examName", examName,
                "context", context,
                "existingQuestions", existingQuestionsJson,
                "typeSpecificRules", typeSpecificRules,
                "jsonFormat", jsonFormat
            )
        );
    }
    
    /**
     * Returns type-specific rules for the prompt
     */
    private String getTypeSpecificRules(String questionType) {
        return switch (questionType) {
            case "SINGLE_CHOICE" -> """
                - Chỉ có MỘT đáp án đúng
                - Phải có ít nhất 4 đáp án (A, B, C, D)
                - correctAnswer là string (ví dụ: "A")
                - Câu hỏi phải rõ ràng, có thể trả lời bằng một đáp án duy nhất
                """;
            case "MULTIPLE_CHOICE" -> """
                - Có TỐI THIỂU 5 đáp án (A, B, C, D, E...)
                - Có ÍT NHẤT 2 đáp án đúng
                - correctAnswer là mảng string (ví dụ: ["A", "B"])
                - Câu hỏi phải yêu cầu chọn nhiều đáp án đúng
                """;
            case "TRUE_FALSE" -> """
                - Chỉ có 2 khả năng: TRUE hoặc FALSE
                - correctAnswer là "TRUE" hoặc "FALSE" (chữ hoa)
                - Câu hỏi phải là phát biểu có thể xác định đúng/sai
                - KHÔNG có trường "options"
                """;
            case "ESSAY" -> """
                - KHÔNG có trường "options"
                - KHÔNG có trường "correctAnswer"
                - Chỉ có "type" và "question"
                - Câu hỏi yêu cầu giải thích, phân tích hoặc trình bày chi tiết
                - QUAN TRỌNG: Nếu câu hỏi có nhiều dòng, phải sử dụng \\n để xuống dòng trong JSON (ví dụ: "Câu hỏi dòng 1\\nCâu hỏi dòng 2")
                """;
            default -> "";
        };
    }
    
    /**
     * Returns JSON format example for the question type
     */
    private String getJsonFormatForType(String questionType) {
        return switch (questionType) {
            case "SINGLE_CHOICE" -> """
                [
                  {{
                    "type": "SINGLE_CHOICE",
                    "question": "Câu hỏi viết hoa chữ cái đầu?",
                    "options": {{
                      "A": "Đáp án a",
                      "B": "Đáp án b",
                      "C": "Đáp án c",
                      "D": "Đáp án d"
                    }},
                    "correctAnswer": "A"
                  }}
                ]
                """;
            case "MULTIPLE_CHOICE" -> """
                [
                  {{
                    "type": "MULTIPLE_CHOICE",
                    "question": "Những phát biểu sau đây đúng?",
                    "options": {{
                      "A": "Đáp án a",
                      "B": "Đáp án b",
                      "C": "Đáp án c",
                      "D": "Đáp án d",
                      "E": "Đáp án e"
                    }},
                    "correctAnswer": ["A", "B"]
                  }}
                ]
                """;
            case "TRUE_FALSE" -> """
                [
                  {{
                    "type": "TRUE_FALSE",
                    "question": "Phát biểu này đúng hay sai?",
                    "correctAnswer": "TRUE"
                  }}
                ]
                """;
            case "ESSAY" -> """
                [
                  {{
                    "type": "ESSAY",
                    "question": "Yêu cầu giải thích hoặc phân tích? Nếu có nhiều dòng, dùng \\n để xuống dòng."
                  }}
                ]
                """;
            default -> "[]";
        };
    }
    
    /**
     * Default type-specific prompt template if file cannot be loaded
     */
    private String getDefaultPromptTemplateByType() {
        return """
            Bạn là giảng viên của học viện quân sự. Tạo {count} câu hỏi loại {questionType} dựa trên nội dung tài liệu.
            
            Tên đề thi: {examName}
            Loại câu hỏi: {questionType}
            Số lượng: {count} câu hỏi (PHẢI CHÍNH XÁC)
            
            NỘI DUNG TÀI LIỆU:
            {context}
            
            CÁC CÂU HỎI ĐÃ TẠO TRƯỚC ĐÓ (TRÁNH TRÙNG LẶP):
            {existingQuestions}
            
            QUY TẮC:
            {typeSpecificRules}
            
            ĐỊNH DẠNG JSON:
            {jsonFormat}
            
            Trả về CHÍNH XÁC {count} câu hỏi loại {questionType} trong mảng JSON.
            """;
    }
    
    private List<Question> parseQuestions(String jsonResponse) {
        try {
            String cleanedJson = cleanJsonResponse(jsonResponse);
            
            // Try to parse with lenient settings first
            try {
                return objectMapper.readValue(cleanedJson, new TypeReference<List<Question>>() {});
            } catch (Exception e) {
                // If parsing fails, try to fix common JSON issues
                log.warn("Initial JSON parse failed, attempting to fix JSON issues: {}", e.getMessage());
                String fixedJson = fixJsonIssues(cleanedJson);
                return objectMapper.readValue(fixedJson, new TypeReference<List<Question>>() {});
            }
        } catch (Exception e) {
            log.error("Error parsing questions JSON: {}", jsonResponse, e);
            throw new RuntimeException("Failed to parse AI response as JSON", e);
        }
    }
    
    /**
     * Cleans the JSON response by removing markdown code blocks
     */
    private String cleanJsonResponse(String jsonResponse) {
        String cleaned = jsonResponse.trim();
        
        // Remove markdown code blocks
        if (cleaned.startsWith("```json")) {
            cleaned = cleaned.substring(7);
        } else if (cleaned.startsWith("```")) {
            cleaned = cleaned.substring(3);
        }
        
        if (cleaned.endsWith("```")) {
            cleaned = cleaned.substring(0, cleaned.length() - 3);
        }
        
        cleaned = cleaned.trim();
        
        // Try to extract JSON array if wrapped in other text
        int arrayStart = cleaned.indexOf('[');
        int arrayEnd = cleaned.lastIndexOf(']');
        if (arrayStart >= 0 && arrayEnd > arrayStart) {
            cleaned = cleaned.substring(arrayStart, arrayEnd + 1);
        }
        
        return cleaned;
    }
    
    /**
     * Fixes common JSON issues like unescaped newlines in strings
     */
    private String fixJsonIssues(String json) {
        StringBuilder fixed = new StringBuilder();
        boolean inString = false;
        boolean escaped = false;
        
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            
            if (escaped) {
                fixed.append(c);
                escaped = false;
                continue;
            }
            
            if (c == '\\') {
                fixed.append(c);
                escaped = true;
                continue;
            }
            
            if (c == '"' && (i == 0 || json.charAt(i - 1) != '\\')) {
                inString = !inString;
                fixed.append(c);
                continue;
            }
            
            if (inString) {
                // Inside a string, escape newlines and other control characters
                if (c == '\n') {
                    fixed.append("\\n");
                } else if (c == '\r') {
                    fixed.append("\\r");
                } else if (c == '\t') {
                    fixed.append("\\t");
                } else if (c < 32 && c != ' ') {
                    // Escape other control characters
                    fixed.append(String.format("\\u%04x", (int) c));
                } else {
                    fixed.append(c);
                }
            } else {
                fixed.append(c);
            }
        }
        
        return fixed.toString();
    }
    
    public List<Exam> getAllExams() {
        return examRepository.findAllByOrderByCreatedAtDesc();
    }
    
    public Exam getExamById(Long id) {
        return examRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Exam not found with id: " + id));
    }
    
    /**
     * Adjusts question counts to match requested counts
     * - If less than requested: generates missing questions
     * - If more than requested: removes excess questions from the end
     */
    private List<Question> adjustQuestionCounts(
            List<Question> questions,
            ExamGenerationRequest request,
            String context,
            DocumentEntity document) {
        
        // Count current questions by type
        List<Question> singleChoiceQuestions = questions.stream()
                .filter(q -> "SINGLE_CHOICE".equals(q.getType()))
                .collect(Collectors.toList());
        List<Question> multipleChoiceQuestions = questions.stream()
                .filter(q -> "MULTIPLE_CHOICE".equals(q.getType()))
                .collect(Collectors.toList());
        List<Question> trueFalseQuestions = questions.stream()
                .filter(q -> "TRUE_FALSE".equals(q.getType()))
                .collect(Collectors.toList());
        List<Question> essayQuestions = questions.stream()
                .filter(q -> "ESSAY".equals(q.getType()))
                .collect(Collectors.toList());
        
        // Calculate differences
        int singleChoiceDiff = request.getSingleChoiceCount() - singleChoiceQuestions.size();
        int multipleChoiceDiff = request.getMultipleChoiceCount() - multipleChoiceQuestions.size();
        int trueFalseDiff = request.getTrueFalseCount() - trueFalseQuestions.size();
        int essayDiff = request.getEssayCount() - essayQuestions.size();
        
        // Trim excess questions (remove from the end)
        if (singleChoiceDiff < 0) {
            singleChoiceQuestions = singleChoiceQuestions.subList(0, request.getSingleChoiceCount());
            log.info("Trimmed {} excess SINGLE_CHOICE questions", -singleChoiceDiff);
        }
        if (multipleChoiceDiff < 0) {
            multipleChoiceQuestions = multipleChoiceQuestions.subList(0, request.getMultipleChoiceCount());
            log.info("Trimmed {} excess MULTIPLE_CHOICE questions", -multipleChoiceDiff);
        }
        if (trueFalseDiff < 0) {
            trueFalseQuestions = trueFalseQuestions.subList(0, request.getTrueFalseCount());
            log.info("Trimmed {} excess TRUE_FALSE questions", -trueFalseDiff);
        }
        if (essayDiff < 0) {
            essayQuestions = essayQuestions.subList(0, request.getEssayCount());
            log.info("Trimmed {} excess ESSAY questions", -essayDiff);
        }
        
        // Generate missing questions
        List<Question> allQuestions = new ArrayList<>();
        allQuestions.addAll(singleChoiceQuestions);
        allQuestions.addAll(multipleChoiceQuestions);
        allQuestions.addAll(trueFalseQuestions);
        allQuestions.addAll(essayQuestions);
        
        if (singleChoiceDiff > 0 || multipleChoiceDiff > 0 || trueFalseDiff > 0 || essayDiff > 0) {
            log.info("Generating missing questions: single={}, multiple={}, trueFalse={}, essay={}",
                    singleChoiceDiff > 0 ? singleChoiceDiff : 0,
                    multipleChoiceDiff > 0 ? multipleChoiceDiff : 0,
                    trueFalseDiff > 0 ? trueFalseDiff : 0,
                    essayDiff > 0 ? essayDiff : 0);
            
            List<Question> missingQuestions = generateMissingQuestions(
                    request, context, singleChoiceDiff, multipleChoiceDiff, trueFalseDiff, essayDiff);
            allQuestions.addAll(missingQuestions);
        }
        
        return allQuestions;
    }
    
    /**
     * Generates missing questions of specific types
     */
    private List<Question> generateMissingQuestions(
            ExamGenerationRequest request,
            String context,
            int singleChoiceNeeded,
            int multipleChoiceNeeded,
            int trueFalseNeeded,
            int essayNeeded) {
        
        if (singleChoiceNeeded <= 0 && multipleChoiceNeeded <= 0 && 
            trueFalseNeeded <= 0 && essayNeeded <= 0) {
            return Collections.emptyList();
        }
        
        // Create a new request for missing questions only
        ExamGenerationRequest missingRequest = new ExamGenerationRequest();
        missingRequest.setDocumentId(request.getDocumentId());
        missingRequest.setExamName(request.getExamName());
        missingRequest.setTotalQuestions(singleChoiceNeeded + multipleChoiceNeeded + 
                                       trueFalseNeeded + essayNeeded);
        missingRequest.setSingleChoiceCount(Math.max(0, singleChoiceNeeded));
        missingRequest.setMultipleChoiceCount(Math.max(0, multipleChoiceNeeded));
        missingRequest.setTrueFalseCount(Math.max(0, trueFalseNeeded));
        missingRequest.setEssayCount(Math.max(0, essayNeeded));
        
        // Build prompt for missing questions
        String prompt = buildPrompt(missingRequest, context);
        
        // Add instruction to avoid duplicating existing questions
        prompt += "\n\nQUAN TRỌNG: Tạo các câu hỏi MỚI, KHÔNG trùng lặp với các câu hỏi đã tạo trước đó.";
        
        // Generate missing questions
        String aiResponse = chatClient.prompt()
                .user(prompt)
                .call()
                .content();
        
        log.debug("AI Response for missing questions: {}", aiResponse);
        
        // Parse and return
        return parseQuestions(aiResponse);
    }
}

