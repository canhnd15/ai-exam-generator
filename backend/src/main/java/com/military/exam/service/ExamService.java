package com.military.exam.service;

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
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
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
    
    @Transactional
    public Exam generateExam(ExamGenerationRequest request) {
        // Validate question counts
        int total = request.getSingleChoiceCount() + 
                   request.getMultipleChoiceCount() + 
                   request.getTrueFalseCount() + 
                   request.getEssayCount();
        
        if (total != request.getTotalQuestions()) {
            throw new IllegalArgumentException(
                "Tổng số câu hỏi từng loại (" + total + ") không khớp với tổng số câu hỏi (" + 
                request.getTotalQuestions() + ")"
            );
        }
        
        // Get document
        DocumentEntity document = documentRepository.findById(request.getDocumentId())
                .orElseThrow(() -> new RuntimeException("Document not found with id: " + request.getDocumentId()));
        
        // Retrieve relevant chunks from vector store - search with document context
        String searchQuery = "Nội dung tài liệu " + document.getOriginalFileName();
        List<org.springframework.ai.document.Document> relevantDocs = vectorStore.similaritySearch(
            SearchRequest.builder()
                .query(searchQuery)
                .topK(20)
                .similarityThreshold(0.5)
                .build()
        );
        
        // Filter by document ID
        String documentIdStr = document.getId().toString();
        List<org.springframework.ai.document.Document> documentChunks = relevantDocs.stream()
                .filter(doc -> documentIdStr.equals(doc.getMetadata().get("documentId")))
                .collect(Collectors.toList());
        
        // If no chunks found, try to get more results
        if (documentChunks.isEmpty()) {
            relevantDocs = vectorStore.similaritySearch(
                SearchRequest.builder()
                    .query(searchQuery)
                    .topK(50)
                    .similarityThreshold(0.3)
                    .build()
            );
            documentChunks = relevantDocs.stream()
                    .filter(doc -> documentIdStr.equals(doc.getMetadata().get("documentId")))
                    .toList();
        }
        
        // Combine chunks into context
        String context = documentChunks.stream()
                .map(Document::getText)
                .collect(Collectors.joining("\n\n"));
        
        // Build prompt
        String prompt = buildPrompt(request, context);
        
        // Generate exam using AI
        String aiResponse = chatClient.prompt()
                .user(prompt)
                .call()
                .content();
        
        // Parse JSON response
        List<Question> questions = parseQuestions(aiResponse);
        
        // Validate question counts match expected numbers
        long singleChoiceCount = questions.stream().filter(q -> "SINGLE_CHOICE".equals(q.getType())).count();
        long multipleChoiceCount = questions.stream().filter(q -> "MULTIPLE_CHOICE".equals(q.getType())).count();
        long trueFalseCount = questions.stream().filter(q -> "TRUE_FALSE".equals(q.getType())).count();
        long essayCount = questions.stream().filter(q -> "ESSAY".equals(q.getType())).count();
        
        if (questions.size() != request.getTotalQuestions() ||
            singleChoiceCount != request.getSingleChoiceCount() ||
            multipleChoiceCount != request.getMultipleChoiceCount() ||
            trueFalseCount != request.getTrueFalseCount() ||
            essayCount != request.getEssayCount()) {
            log.warn("Generated questions don't match requested counts. Expected: total={}, single={}, multiple={}, trueFalse={}, essay={}. " +
                    "Got: total={}, single={}, multiple={}, trueFalse={}, essay={}",
                    request.getTotalQuestions(), request.getSingleChoiceCount(), request.getMultipleChoiceCount(),
                    request.getTrueFalseCount(), request.getEssayCount(),
                    questions.size(), singleChoiceCount, multipleChoiceCount, trueFalseCount, essayCount);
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
        exam.setExamContent(aiResponse);
        
        return examRepository.save(exam);
    }
    
    private String buildPrompt(ExamGenerationRequest request, String context) {
        return String.format(
            "Bạn là một giảng viên quân sự chuyên tạo đề thi. Nhiệm vụ của bạn là tạo một đề thi dựa trên nội dung tài liệu được cung cấp.\n\n" +
            "YÊU CẦU QUAN TRỌNG:\n" +
            "- TẤT CẢ các câu hỏi PHẢI được tạo dựa trên nội dung tài liệu được cung cấp bên dưới\n" +
            "- KHÔNG được tạo câu hỏi ngoài nội dung tài liệu\n" +
            "- Tất cả câu hỏi và đáp án phải bằng tiếng Việt\n\n" +
            "THÔNG TIN ĐỀ THI:\n" +
            "- Tên đề thi: %s\n" +
            "- Tổng số câu hỏi: %d\n" +
            "- Số câu trắc nghiệm một lựa chọn: %d\n" +
            "- Số câu trắc nghiệm nhiều lựa chọn: %d\n" +
            "- Số câu đúng/sai: %d\n" +
            "- Số câu tự luận: %d\n\n" +
            "NỘI DUNG TÀI LIỆU:\n%s\n\n" +
            "ĐỊNH DẠNG ĐẦU RA:\n" +
            "Trả về một mảng JSON với các câu hỏi. Mỗi câu hỏi có cấu trúc:\n" +
            "- type: \"SINGLE_CHOICE\", \"MULTIPLE_CHOICE\", \"TRUE_FALSE\", hoặc \"ESSAY\"\n" +
            "- question: Nội dung câu hỏi (bằng tiếng Việt, in hoa)\n" +
            "- options: Đối với SINGLE_CHOICE và MULTIPLE_CHOICE, là object với các key A, B, C, D, E...\n" +
            "- correctAnswer: Đối với SINGLE_CHOICE là string (ví dụ: \"A\"), đối với MULTIPLE_CHOICE là mảng (ví dụ: [\"A\", \"B\", \"C\"]), đối với TRUE_FALSE là \"TRUE\" hoặc \"FALSE\", đối với ESSAY thì không có trường này\n\n" +
            "VÍ DỤ ĐỊNH DẠNG:\n" +
            "[\n" +
            "  {\n" +
            "    \"type\": \"SINGLE_CHOICE\",\n" +
            "    \"question\": \"CÂU HỎI 1?\",\n" +
            "    \"options\": {\"A\": \"Đáp án A\", \"B\": \"Đáp án B\", \"C\": \"Đáp án C\", \"D\": \"Đáp án D\"},\n" +
            "    \"correctAnswer\": \"A\"\n" +
            "  },\n" +
            "  {\n" +
            "    \"type\": \"MULTIPLE_CHOICE\",\n" +
            "    \"question\": \"CÂU HỎI 2?\",\n" +
            "    \"options\": {\"A\": \"Đáp án A\", \"B\": \"Đáp án B\", \"C\": \"Đáp án C\"},\n" +
            "    \"correctAnswer\": [\"A\", \"B\"]\n" +
            "  },\n" +
            "  {\n" +
            "    \"type\": \"TRUE_FALSE\",\n" +
            "    \"question\": \"CÂU HỎI 3?\",\n" +
            "    \"correctAnswer\": \"TRUE\"\n" +
            "  },\n" +
            "  {\n" +
            "    \"type\": \"ESSAY\",\n" +
            "    \"question\": \"CÂU HỎI 4?\"\n" +
            "  }\n" +
            "]\n\n" +
            "Hãy tạo đề thi theo yêu cầu trên và trả về chỉ JSON, không có text thêm.",
            request.getExamName(),
            request.getTotalQuestions(),
            request.getSingleChoiceCount(),
            request.getMultipleChoiceCount(),
            request.getTrueFalseCount(),
            request.getEssayCount(),
            context
        );
    }
    
    private List<Question> parseQuestions(String jsonResponse) {
        try {
            String cleanedJson = jsonResponse.trim();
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
            log.error("Error parsing questions JSON: {}", jsonResponse, e);
            throw new RuntimeException("Failed to parse AI response as JSON", e);
        }
    }
    
    public List<Exam> getAllExams() {
        return examRepository.findAllByOrderByCreatedAtDesc();
    }
    
    public Exam getExamById(Long id) {
        return examRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Exam not found with id: " + id));
    }
}

