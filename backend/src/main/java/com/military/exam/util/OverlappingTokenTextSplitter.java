package com.military.exam.util;

import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Custom text splitter that adds overlap functionality to TokenTextSplitter.
 * This ensures continuity between chunks by overlapping content from previous chunks.
 */
public class OverlappingTokenTextSplitter {
    
    private final TokenTextSplitter tokenTextSplitter;
    private final int overlapTokens;
    
    /**
     * Creates a new OverlappingTokenTextSplitter.
     * 
     * @param chunkSize The target size of each chunk in tokens
     * @param minChunkSizeChars Minimum size of a chunk in characters
     * @param overlapTokens Number of tokens to overlap between consecutive chunks
     */
    public OverlappingTokenTextSplitter(int chunkSize, int minChunkSizeChars, int overlapTokens) {
        this.tokenTextSplitter = TokenTextSplitter.builder()
                .withChunkSize(chunkSize)
                .withMinChunkSizeChars(minChunkSizeChars)
                .build();
        this.overlapTokens = Math.max(0, overlapTokens);
    }
    
    /**
     * Splits documents into chunks with overlap.
     * 
     * @param documents List of documents to split
     * @return List of chunks with overlap between consecutive chunks
     */
    public List<Document> apply(List<Document> documents) {
        // First, get initial chunks without overlap
        List<Document> initialChunks = tokenTextSplitter.apply(documents);
        
        if (initialChunks.isEmpty() || overlapTokens == 0) {
            return initialChunks;
        }
        
        List<Document> overlappingChunks = new ArrayList<>();
        
        for (int i = 0; i < initialChunks.size(); i++) {
            Document currentChunk = initialChunks.get(i);
            String currentText = currentChunk.getText();
            
            if (i == 0) {
                // First chunk: no overlap needed
                overlappingChunks.add(currentChunk);
            } else {
                // Get previous chunk text for overlap
                Document previousChunk = initialChunks.get(i - 1);
                String previousText = previousChunk.getText();
                
                // Extract overlap text from previous chunk
                String overlapText = extractOverlapText(previousText, overlapTokens);
                
                // Prepend overlap to current chunk
                String overlappedText = overlapText + currentText;
                
                // Create new document with overlapped text
                Document overlappedChunk = new Document(
                    overlappedText,
                    copyMetadata(currentChunk.getMetadata())
                );
                
                overlappingChunks.add(overlappedChunk);
            }
        }
        
        return overlappingChunks;
    }
    
    /**
     * Extracts the last N tokens from text for overlap.
     * Uses a simple heuristic: approximately 4 characters per token.
     * 
     * @param text The text to extract overlap from
     * @param overlapTokens Number of tokens to extract
     * @return The overlap text (last N tokens worth of characters)
     */
    private String extractOverlapText(String text, int overlapTokens) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        
        // Approximate tokens: ~4 characters per token (conservative estimate)
        int overlapChars = overlapTokens * 4;
        
        if (overlapChars >= text.length()) {
            // If overlap is larger than text, return entire text
            return text + "\n\n";
        }
        
        // Extract last N characters, but try to break at word boundaries
        int startIndex = Math.max(0, text.length() - overlapChars);
        
        // Try to find a word boundary (space, newline, punctuation)
        for (int i = startIndex; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || c == '\n' || c == '\r') {
                startIndex = i + 1;
                break;
            }
        }
        
        String overlap = text.substring(startIndex);
        
        // Add separator if overlap doesn't end with whitespace
        if (!overlap.isEmpty() && !Character.isWhitespace(overlap.charAt(overlap.length() - 1))) {
            return "\n\n" + overlap + "\n\n";
        }
        
        return "\n\n" + overlap;
    }
    
    /**
     * Creates a copy of the metadata map.
     * 
     * @param originalMetadata Original metadata map
     * @return New map with copied metadata
     */
    private Map<String, Object> copyMetadata(Map<String, Object> originalMetadata) {
        return originalMetadata != null ? 
            new java.util.HashMap<>(originalMetadata) : 
            new java.util.HashMap<>();
    }
}

