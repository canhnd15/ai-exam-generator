package com.military.exam.service;

import com.military.exam.entity.DocumentEntity;
import com.military.exam.repository.DocumentRepository;
import com.military.exam.util.OverlappingTokenTextSplitter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.FileSystemResource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DocumentService {
    
    private final DocumentRepository documentRepository;
    private final VectorStore vectorStore;
    
    @Value("${app.upload.dir}")
    private String uploadDir;
    
    @Value("${app.chunk.size}")
    private int chunkSize;
    
    @Value("${app.chunk.overlap}")
    private int chunkOverlap;
    
    public DocumentEntity uploadAndProcessDocument(MultipartFile file) throws IOException {
        // Create upload directory if it doesn't exist
        Path uploadPath = Paths.get(uploadDir);
        if (!Files.exists(uploadPath)) {
            Files.createDirectories(uploadPath);
        }
        
        // Generate unique filename
        String originalFileName = file.getOriginalFilename();
        String fileExtension = originalFileName.substring(originalFileName.lastIndexOf("."));
        String uniqueFileName = UUID.randomUUID().toString() + fileExtension;
        Path filePath = uploadPath.resolve(uniqueFileName);
        
        // Save file
        Files.copy(file.getInputStream(), filePath);
        
        // Save document metadata first to get ID
        DocumentEntity document = new DocumentEntity();
        document.setFileName(uniqueFileName);
        document.setOriginalFileName(originalFileName);
        document.setFileType(fileExtension.toUpperCase().replace(".", ""));
        document.setFileSize(file.getSize());
        document.setFilePath(filePath.toString());
        document = documentRepository.save(document);
        
        // Read document using Spring AI document readers
        List<Document> aiDocuments = readDocument(filePath.toFile(), fileExtension);
        
        // Use custom splitter with overlap support
        OverlappingTokenTextSplitter textSplitter = new OverlappingTokenTextSplitter(
                chunkSize,
                Math.max(100, chunkSize / 4),
                chunkOverlap
        );
        List<Document> chunks = textSplitter.apply(aiDocuments);
        
        String documentIdStr = document.getId().toString();
        for (Document chunk : chunks) {
            chunk.getMetadata().put("documentId", documentIdStr);
            chunk.getMetadata().put("fileName", originalFileName);
        }
        
        // Store in vector database
        vectorStore.add(chunks);
        
        // Update chunk count
        document.setChunkCount(chunks.size());
        return documentRepository.save(document);
    }
    
    private List<Document> readDocument(File file, String fileExtension) {
        FileSystemResource resource = new FileSystemResource(file);
        List<Document> documents;
        
        try {
            if (fileExtension.equalsIgnoreCase(".pdf")) {
                PagePdfDocumentReader pdfReader = new PagePdfDocumentReader(resource);
                documents = pdfReader.get();
            } else if (fileExtension.equalsIgnoreCase(".doc") || fileExtension.equalsIgnoreCase(".docx")) {
                log.info("Reading {} file using TikaDocumentReader", fileExtension);
                TikaDocumentReader tikaReader = new TikaDocumentReader(resource);
                documents = tikaReader.get();
                log.info("Successfully read {} document, extracted {} pages", fileExtension, documents.size());
            } else {
                throw new IllegalArgumentException("Unsupported file type: " + fileExtension);
            }
        } catch (Exception e) {
            log.error("Error reading document with extension {}: {}", fileExtension, e.getMessage(), e);
            throw new RuntimeException("Failed to read document: " + e.getMessage(), e);
        }
        
        return documents;
    }
    
    public List<DocumentEntity> getAllDocuments() {
        return documentRepository.findAllByOrderByUploadedAtDesc();
    }
    
    public DocumentEntity getDocumentById(Long id) {
        return documentRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Document not found with id: " + id));
    }
}

