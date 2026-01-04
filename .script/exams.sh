#!/bin/bash

# Cross-platform exam management script
# Works on Windows (Git Bash/WSL), Linux, and macOS

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Configuration
# Default backend URL - can be overridden with API_BASE_URL environment variable
BACKEND_URL="${BACKEND_URL:-http://localhost:8080}"
API_BASE_URL="${API_BASE_URL:-${BACKEND_URL}/api}"
DOCUMENTS_DIR="${DOCUMENTS_DIR:-../documents}"
GENERATED_EXAM_DIR="${GENERATED_EXAM_DIR:-../generated-exam}"

# Ensure API_BASE_URL is always a full URL
if [[ ! "$API_BASE_URL" =~ ^https?:// ]]; then
    # If it doesn't start with http:// or https://, prepend http://localhost:8080
    if [[ "$API_BASE_URL" =~ ^/ ]]; then
        API_BASE_URL="http://localhost:8080$API_BASE_URL"
    else
        API_BASE_URL="http://localhost:8080/$API_BASE_URL"
    fi
fi

# Debug: Show the API base URL being used (can be removed in production)
# echo "Using API Base URL: $API_BASE_URL" >&2

# Check if curl is available
if ! command -v curl &> /dev/null; then
    echo -e "${RED}Error: curl is not installed. Please install curl first.${NC}"
    exit 1
fi

# Check if jq is available (for JSON parsing, optional but helpful)
HAS_JQ=false
if command -v jq &> /dev/null; then
    HAS_JQ=true
fi

# Function to print header
print_header() {
    echo -e "${BLUE}========================================${NC}"
    echo -e "${BLUE}  Military Exam Management Script${NC}"
    echo -e "${BLUE}========================================${NC}"
    echo ""
}

# Function to check API connection
check_api() {
    if ! curl -s -f "${API_BASE_URL}/documents" > /dev/null 2>&1; then
        echo -e "${RED}Error: Cannot connect to backend API at ${API_BASE_URL}${NC}"
        echo -e "${YELLOW}Please make sure the backend service is running.${NC}"
        return 1
    fi
    return 0
}

# Function to upload document
upload_document() {
    echo -e "${GREEN}=== TẢI TÀI LIỆU ===${NC}"
    echo ""
    
    # Check if documents directory exists
    if [ ! -d "$DOCUMENTS_DIR" ]; then
        echo -e "${YELLOW}Documents directory not found: $DOCUMENTS_DIR${NC}"
        echo -e "${YELLOW}Creating directory...${NC}"
        mkdir -p "$DOCUMENTS_DIR"
    fi
    
    # List available documents
    echo "Available documents in $DOCUMENTS_DIR:"
    echo ""
    
    # Find PDF, DOC, DOCX files
    files=()
    if [ -d "$DOCUMENTS_DIR" ]; then
        while IFS= read -r -d '' file; do
            files+=("$file")
        done < <(find "$DOCUMENTS_DIR" -maxdepth 1 -type f \( -iname "*.pdf" -o -iname "*.doc" -o -iname "*.docx" \) -print0 2>/dev/null)
    fi
    
    if [ ${#files[@]} -eq 0 ]; then
        echo -e "${RED}No PDF, DOC, or DOCX files found in $DOCUMENTS_DIR${NC}"
        echo ""
        read -p "Press Enter to return to menu..."
        return
    fi
    
    # Display files with numbers
    echo -e "${BLUE}Select a document to upload:${NC}"
    for i in "${!files[@]}"; do
        filename=$(basename "${files[$i]}")
        echo "  $((i+1)). $filename"
    done
    echo "  0. Cancel"
    echo ""
    
    read -p "Enter your choice (0-${#files[@]}): " choice
    
    if [ "$choice" = "0" ] || [ -z "$choice" ]; then
        echo "Cancelled."
        return
    fi
    
    # Validate choice
    if ! [[ "$choice" =~ ^[0-9]+$ ]] || [ "$choice" -lt 1 ] || [ "$choice" -gt "${#files[@]}" ]; then
        echo -e "${RED}Invalid choice.${NC}"
        read -p "Press Enter to return to menu..."
        return
    fi
    
    selected_file="${files[$((choice-1))]}"
    filename=$(basename "$selected_file")
    
    echo ""
    echo -e "${YELLOW}Uploading: $filename${NC}"
    echo "Please wait..."
    
    # Upload file using curl
    response=$(curl -s -w "\n%{http_code}" -X POST \
        -F "file=@$selected_file" \
        "${API_BASE_URL}/documents/upload")
    
    http_code=$(echo "$response" | tail -n1)
    body=$(echo "$response" | sed '$d')
    
    if [ "$http_code" = "201" ]; then
        if [ "$HAS_JQ" = true ]; then
            doc_name=$(echo "$body" | jq -r '.originalFileName // .fileName // "Unknown"')
            doc_id=$(echo "$body" | jq -r '.id // "Unknown"')
            echo -e "${GREEN}✓ Upload successful!${NC}"
            echo -e "  Document ID: $doc_id"
            echo -e "  File name: $doc_name"
        else
            echo -e "${GREEN}✓ Upload successful!${NC}"
            echo "$body"
        fi
    else
        if [ "$HAS_JQ" = true ]; then
            error_msg=$(echo "$body" | jq -r '.message // "Unknown error"')
            echo -e "${RED}✗ Upload failed: $error_msg${NC}"
        else
            echo -e "${RED}✗ Upload failed (HTTP $http_code)${NC}"
            echo "$body"
        fi
    fi
    
    echo ""
    read -p "Press Enter to return to menu..."
}

# Function to list documents
list_documents() {
    echo -e "${GREEN}=== DANH SÁCH TÀI LIỆU ĐÃ UPLOAD ===${NC}"
    echo ""
    
    echo "Fetching documents..."
    response=$(curl -s -w "\n%{http_code}" "${API_BASE_URL}/documents")
    http_code=$(echo "$response" | tail -n1)
    body=$(echo "$response" | sed '$d')
    
    if [ "$http_code" != "200" ]; then
        echo -e "${RED}Error fetching documents (HTTP $http_code)${NC}"
        echo "$body"
        echo ""
        read -p "Press Enter to return to menu..."
        return
    fi
    
    if [ "$HAS_JQ" = true ]; then
        doc_count=$(echo "$body" | jq 'length')
        if [ "$doc_count" -eq 0 ]; then
            echo -e "${YELLOW}No documents found.${NC}"
        else
            echo -e "${BLUE}Found $doc_count document(s):${NC}"
            echo ""
            echo -e "${BLUE}ID${NC}  ${BLUE}Name${NC}                    ${BLUE}Type${NC}"
            echo "----------------------------------------"
            echo "$body" | jq -r '.[] | "\(.id)   \(.originalFileName)   \(.fileType)"'
        fi
    else
        echo "$body"
    fi
    
    echo ""
    read -p "Press Enter to return to menu..."
}

# Function to get document list and return selected ID
select_document() {
    echo "Fetching documents..." >&2
    response=$(curl -s -w "\n%{http_code}" "${API_BASE_URL}/documents")
    http_code=$(echo "$response" | tail -n1)
    body=$(echo "$response" | sed '$d')
    
    if [ "$http_code" != "200" ]; then
        echo -e "${RED}Error fetching documents (HTTP $http_code)${NC}" >&2
        return 1
    fi
    
    if [ "$HAS_JQ" = true ]; then
        doc_count=$(echo "$body" | jq 'length')
        if [ "$doc_count" -eq 0 ]; then
            echo -e "${RED}No documents found. Please upload a document first.${NC}" >&2
            return 1
        fi
        
        echo "" >&2
        echo -e "${BLUE}Available documents:${NC}" >&2
        echo "" >&2
        echo -e "${BLUE}ID${NC}  ${BLUE}Name${NC}                    ${BLUE}Type${NC}" >&2
        echo "----------------------------------------" >&2
        echo "$body" | jq -r '.[] | "\(.id)   \(.originalFileName)   \(.fileType)"' >&2
        echo "" >&2
        
        echo -n "Enter document ID: " >&2
        read doc_id
        
        # Validate document exists
        if ! echo "$body" | jq -e ".[] | select(.id == $doc_id)" > /dev/null 2>&1; then
            echo -e "${RED}Invalid document ID.${NC}" >&2
            return 1
        fi
        
        echo "$doc_id"
        return 0
    else
        # Fallback without jq - just show raw JSON and ask for ID
        echo "$body" >&2
        echo "" >&2
        echo -n "Enter document ID: " >&2
        read doc_id
        echo "$doc_id"
        return 0
    fi
}

# Function to generate exam
generate_exam() {
    echo -e "${GREEN}=== TẠO ĐỀ THI ===${NC}"
    echo ""
    
    # Select document
    doc_id=$(select_document)
    if [ $? -ne 0 ] || [ -z "$doc_id" ]; then
        echo "Cancelled."
        read -p "Press Enter to return to menu..."
        return
    fi
    
    # Get exam name
    echo ""
    read -p "Enter exam name: " exam_name
    if [ -z "$exam_name" ]; then
        echo -e "${RED}Exam name is required.${NC}"
        read -p "Press Enter to return to menu..."
        return
    fi
    
    # Get question counts
    echo ""
    echo "Enter number of questions for each type:"
    read -p "  Single choice questions: " single_count
    read -p "  Multiple choice questions: " multiple_count
    read -p "  True/False questions: " truefalse_count
    read -p "  Essay questions: " essay_count
    
    # Validate inputs
    single_count=${single_count:-0}
    multiple_count=${multiple_count:-0}
    truefalse_count=${truefalse_count:-0}
    essay_count=${essay_count:-0}
    
    total=$((single_count + multiple_count + truefalse_count + essay_count))
    
    if [ "$total" -eq 0 ]; then
        echo -e "${RED}At least one question type must have a count greater than 0.${NC}"
        read -p "Press Enter to return to menu..."
        return
    fi
    
    echo ""
    echo -e "${YELLOW}Generating exam with:${NC}"
    echo "  Document ID: $doc_id"
    echo "  Exam name: $exam_name"
    echo "  Single choice: $single_count"
    echo "  Multiple choice: $multiple_count"
    echo "  True/False: $truefalse_count"
    echo "  Essay: $essay_count"
    echo "  Total: $total"
    echo ""
    echo "This may take a while. Please wait..."
    echo ""
    
    # Generate questions by type (similar to UI flow)
    # Initialize as empty JSON arrays (not strings)
    all_questions="[]"
    existing_questions="[]"
    
    # Validate initial JSON arrays
    if [ "$HAS_JQ" = true ]; then
        # Verify they are valid JSON
        if ! echo "$existing_questions" | jq empty 2>/dev/null; then
            echo -e "${RED}✗ Error: Invalid initial JSON for existing_questions${NC}"
            existing_questions="[]"
        fi
    fi
    
    # Generate single choice questions
    if [ "$single_count" -gt 0 ]; then
        echo -e "${YELLOW}Generating $single_count single choice question(s)...${NC}"
        if [ "$HAS_JQ" = true ]; then
            # Use jq to construct JSON, with error handling
            # First verify all variables are set
            if [ -z "$doc_id" ] || [ -z "$exam_name" ] || [ -z "$single_count" ]; then
                echo -e "${RED}✗ Error: Missing required variables${NC}"
                echo "Debug: doc_id='$doc_id', exam_name='$exam_name', single_count='$single_count'"
                read -p "Press Enter to return to menu..."
                return
            fi
            
            # Validate and sanitize existing_questions - ensure it's valid JSON
            if [ -z "$existing_questions" ] || ! echo "$existing_questions" | jq empty 2>/dev/null; then
                echo -e "${YELLOW}Warning: existing_questions is not valid JSON, resetting to empty array${NC}"
                existing_questions="[]"
            fi
            
            # Capture stderr separately to check for errors
            # Use --arg for strings/numbers and --argjson only for JSON arrays/objects
            request_body=$(jq -c -n \
                --arg docId "$doc_id" \
                --arg examName "$exam_name" \
                --arg questionType "SINGLE_CHOICE" \
                --arg count "$single_count" \
                --argjson existing "$existing_questions" \
                '{documentId: ($docId | tonumber), examName: $examName, questionType: $questionType, count: ($count | tonumber), existingQuestions: $existing}' 2>/tmp/jq_error_$$.txt)
            jq_exit_code=$?
            if [ $jq_exit_code -ne 0 ]; then
                echo -e "${RED}✗ Error: jq failed with exit code $jq_exit_code${NC}"
                if [ -f /tmp/jq_error_$$.txt ]; then
                    echo "jq error: $(cat /tmp/jq_error_$$.txt)"
                    rm -f /tmp/jq_error_$$.txt
                fi
                echo "Debug: doc_id='$doc_id', exam_name='$exam_name', single_count='$single_count', existing_questions='$existing_questions'"
                read -p "Press Enter to return to menu..."
                return
            fi
            if [ -z "$request_body" ]; then
                echo -e "${RED}✗ Error: Request body is empty after jq execution${NC}"
                echo "Debug: doc_id='$doc_id', exam_name='$exam_name', single_count='$single_count', existing_questions='$existing_questions'"
                read -p "Press Enter to return to menu..."
                return
            fi
            # Clean up error file if it exists
            rm -f /tmp/jq_error_$$.txt
        else
            # Escape exam name for JSON
            escaped_exam_name=$(echo "$exam_name" | sed 's/"/\\"/g')
            # existing_questions should be a JSON array, not a string
            # Remove quotes if present to ensure it's treated as JSON array
            existing_questions_clean=$(echo "$existing_questions" | sed 's/^"\(.*\)"$/\1/')
            request_body="{\"documentId\":$doc_id,\"examName\":\"$escaped_exam_name\",\"questionType\":\"SINGLE_CHOICE\",\"count\":$single_count,\"existingQuestions\":$existing_questions_clean}"
        fi
        
        # Validate request body is not empty
        if [ -z "$request_body" ]; then
            echo -e "${RED}✗ Error: Request body is empty${NC}"
            echo "Debug info: doc_id=$doc_id, exam_name=$exam_name, single_count=$single_count, existing_questions=$existing_questions"
            read -p "Press Enter to return to menu..."
            return
        fi
        
        response=$(curl -s -w "\n%{http_code}" -X POST \
            -H "Content-Type: application/json" \
            --data-raw "$request_body" \
            "${API_BASE_URL}/exams/generate-question-type")
        
        http_code=$(echo "$response" | tail -n1)
        body=$(echo "$response" | sed '$d')
        
        if [ "$http_code" = "200" ]; then
            if [ "$HAS_JQ" = true ]; then
                # Validate body is valid JSON before merging
                if echo "$body" | jq empty 2>/dev/null; then
                    all_questions=$(echo "$all_questions" | jq -c ". + $body" 2>/dev/null)
                    existing_questions=$(echo "$existing_questions" | jq -c ". + $body" 2>/dev/null)
                    # Validate the result is still valid JSON
                    if ! echo "$existing_questions" | jq empty 2>/dev/null; then
                        echo -e "${YELLOW}Warning: Failed to merge questions, resetting existing_questions${NC}"
                        existing_questions="[]"
                    fi
                    echo -e "${GREEN}✓ Generated $single_count single choice question(s)${NC}"
                else
                    echo -e "${YELLOW}Warning: Invalid JSON in response, skipping merge${NC}"
                    echo -e "${GREEN}✓ Generated $single_count single choice question(s)${NC}"
                fi
            else
                echo -e "${GREEN}✓ Single choice questions generated${NC}"
            fi
        else
            echo -e "${RED}✗ Failed to generate single choice questions (HTTP $http_code)${NC}"
            echo "$body"
            read -p "Press Enter to return to menu..."
            return
        fi
    fi
    
    # Generate multiple choice questions
    if [ "$multiple_count" -gt 0 ]; then
        echo -e "${YELLOW}Generating $multiple_count multiple choice question(s)...${NC}"
        if [ "$HAS_JQ" = true ]; then
            request_body=$(jq -c -n \
                --arg docId "$doc_id" \
                --arg examName "$exam_name" \
                --arg questionType "MULTIPLE_CHOICE" \
                --arg count "$multiple_count" \
                --argjson existing "$existing_questions" \
                '{documentId: ($docId | tonumber), examName: $examName, questionType: $questionType, count: ($count | tonumber), existingQuestions: $existing}')
        else
            escaped_exam_name=$(echo "$exam_name" | sed 's/"/\\"/g')
            existing_questions_clean=$(echo "$existing_questions" | sed 's/^"\(.*\)"$/\1/')
            request_body="{\"documentId\":$doc_id,\"examName\":\"$escaped_exam_name\",\"questionType\":\"MULTIPLE_CHOICE\",\"count\":$multiple_count,\"existingQuestions\":$existing_questions_clean}"
        fi
        response=$(curl -s -w "\n%{http_code}" -X POST \
            -H "Content-Type: application/json" \
            --data-raw "$request_body" \
            "${API_BASE_URL}/exams/generate-question-type")
        
        http_code=$(echo "$response" | tail -n1)
        body=$(echo "$response" | sed '$d')
        
        if [ "$http_code" = "200" ]; then
            if [ "$HAS_JQ" = true ]; then
                all_questions=$(echo "$all_questions" | jq ". + $body")
                existing_questions=$(echo "$existing_questions" | jq ". + $body")
                echo -e "${GREEN}✓ Generated $multiple_count multiple choice question(s)${NC}"
            else
                echo -e "${GREEN}✓ Multiple choice questions generated${NC}"
            fi
        else
            echo -e "${RED}✗ Failed to generate multiple choice questions (HTTP $http_code)${NC}"
            echo "$body"
            read -p "Press Enter to return to menu..."
            return
        fi
    fi
    
    # Generate true/false questions
    if [ "$truefalse_count" -gt 0 ]; then
        echo -e "${YELLOW}Generating $truefalse_count true/false question(s)...${NC}"
        if [ "$HAS_JQ" = true ]; then
            request_body=$(jq -c -n \
                --arg docId "$doc_id" \
                --arg examName "$exam_name" \
                --arg questionType "TRUE_FALSE" \
                --arg count "$truefalse_count" \
                --argjson existing "$existing_questions" \
                '{documentId: ($docId | tonumber), examName: $examName, questionType: $questionType, count: ($count | tonumber), existingQuestions: $existing}')
        else
            escaped_exam_name=$(echo "$exam_name" | sed 's/"/\\"/g')
            existing_questions_clean=$(echo "$existing_questions" | sed 's/^"\(.*\)"$/\1/')
            request_body="{\"documentId\":$doc_id,\"examName\":\"$escaped_exam_name\",\"questionType\":\"TRUE_FALSE\",\"count\":$truefalse_count,\"existingQuestions\":$existing_questions_clean}"
        fi
        response=$(curl -s -w "\n%{http_code}" -X POST \
            -H "Content-Type: application/json" \
            --data-raw "$request_body" \
            "${API_BASE_URL}/exams/generate-question-type")
        
        http_code=$(echo "$response" | tail -n1)
        body=$(echo "$response" | sed '$d')
        
        if [ "$http_code" = "200" ]; then
            if [ "$HAS_JQ" = true ]; then
                all_questions=$(echo "$all_questions" | jq ". + $body")
                existing_questions=$(echo "$existing_questions" | jq ". + $body")
                echo -e "${GREEN}✓ Generated $truefalse_count true/false question(s)${NC}"
            else
                echo -e "${GREEN}✓ True/false questions generated${NC}"
            fi
        else
            echo -e "${RED}✗ Failed to generate true/false questions (HTTP $http_code)${NC}"
            echo "$body"
            read -p "Press Enter to return to menu..."
            return
        fi
    fi
    
    # Generate essay questions
    if [ "$essay_count" -gt 0 ]; then
        echo -e "${YELLOW}Generating $essay_count essay question(s)...${NC}"
        if [ "$HAS_JQ" = true ]; then
            request_body=$(jq -c -n \
                --arg docId "$doc_id" \
                --arg examName "$exam_name" \
                --arg questionType "ESSAY" \
                --arg count "$essay_count" \
                --argjson existing "$existing_questions" \
                '{documentId: ($docId | tonumber), examName: $examName, questionType: $questionType, count: ($count | tonumber), existingQuestions: $existing}')
        else
            escaped_exam_name=$(echo "$exam_name" | sed 's/"/\\"/g')
            existing_questions_clean=$(echo "$existing_questions" | sed 's/^"\(.*\)"$/\1/')
            request_body="{\"documentId\":$doc_id,\"examName\":\"$escaped_exam_name\",\"questionType\":\"ESSAY\",\"count\":$essay_count,\"existingQuestions\":$existing_questions_clean}"
        fi
        response=$(curl -s -w "\n%{http_code}" -X POST \
            -H "Content-Type: application/json" \
            --data-raw "$request_body" \
            "${API_BASE_URL}/exams/generate-question-type")
        
        http_code=$(echo "$response" | tail -n1)
        body=$(echo "$response" | sed '$d')
        
        if [ "$http_code" = "200" ]; then
            if [ "$HAS_JQ" = true ]; then
                all_questions=$(echo "$all_questions" | jq ". + $body")
                existing_questions=$(echo "$existing_questions" | jq ". + $body")
                echo -e "${GREEN}✓ Generated $essay_count essay question(s)${NC}"
            else
                echo -e "${GREEN}✓ Essay questions generated${NC}"
            fi
        else
            echo -e "${RED}✗ Failed to generate essay questions (HTTP $http_code)${NC}"
            echo "$body"
            read -p "Press Enter to return to menu..."
            return
        fi
    fi
    
    # Save exam
    echo ""
    echo -e "${YELLOW}Saving exam...${NC}"
    
    if [ "$HAS_JQ" = true ]; then
        save_request=$(jq -c -n \
            --argjson examRequest "$(jq -c -n \
                --arg docId "$doc_id" \
                --arg examName "$exam_name" \
                --argjson total "$total" \
                --argjson single "$single_count" \
                --argjson multiple "$multiple_count" \
                --argjson truefalse "$truefalse_count" \
                --argjson essay "$essay_count" \
                '{documentId: ($docId | tonumber), examName: $examName, totalQuestions: $total, singleChoiceCount: $single, multipleChoiceCount: $multiple, trueFalseCount: $truefalse, essayCount: $essay}')" \
            --argjson questions "$all_questions" \
            '{examRequest: $examRequest, questions: $questions}')
    else
        # Fallback: create JSON manually (simpler but less robust)
        save_request="{\"examRequest\":{\"documentId\":$doc_id,\"examName\":\"$exam_name\",\"totalQuestions\":$total,\"singleChoiceCount\":$single_count,\"multipleChoiceCount\":$multiple_count,\"trueFalseCount\":$truefalse_count,\"essayCount\":$essay_count},\"questions\":$all_questions}"
    fi
    
    response=$(curl -s -w "\n%{http_code}" -X POST \
        -H "Content-Type: application/json" \
        -d "$save_request" \
        "${API_BASE_URL}/exams/save-exam")
    
    http_code=$(echo "$response" | tail -n1)
    body=$(echo "$response" | sed '$d')
    
    if [ "$http_code" = "201" ]; then
        if [ "$HAS_JQ" = true ]; then
            exam_id=$(echo "$body" | jq -r '.id // "Unknown"')
            echo -e "${GREEN}✓ Exam saved successfully!${NC}"
            echo -e "  Exam ID: $exam_id"
        else
            echo -e "${GREEN}✓ Exam saved successfully!${NC}"
        fi
        
        # Download DOCX file
        echo ""
        echo -e "${YELLOW}Downloading DOCX file...${NC}"
        
        if [ "$HAS_JQ" = true ] && [ -n "$exam_id" ] && [ "$exam_id" != "Unknown" ]; then
            # Create generated-exam directory if it doesn't exist
            if [ ! -d "$GENERATED_EXAM_DIR" ]; then
                mkdir -p "$GENERATED_EXAM_DIR"
            fi
            
            # Sanitize exam name for filename
            safe_name=$(echo "$exam_name" | sed 's/[^a-zA-Z0-9]/_/g')
            # Generate timestamp in format: YYYYMMDD_HHMMSS
            current_time=$(date +"%Y%m%d_%H%M%S")
            output_file="$GENERATED_EXAM_DIR/${safe_name}_${current_time}.docx"
            
            # Download DOCX file with proper binary handling
            # Download to temp file first, then move if successful
            temp_file="${output_file}.tmp"
            
            # Download with proper binary mode and check HTTP status
            http_code=$(curl -s -w "\n%{http_code}" -o "$temp_file" \
                "${API_BASE_URL}/exams/${exam_id}/download/docx")
            
            # Extract HTTP code (last line) and body (everything else)
            actual_http_code=$(echo "$http_code" | tail -n1)
            
            if [ "$actual_http_code" = "200" ] && [ -f "$temp_file" ] && [ -s "$temp_file" ]; then
                # Verify it's a valid DOCX file (DOCX files are ZIP archives, start with "PK")
                if head -c 2 "$temp_file" | grep -q "PK"; then
                    mv "$temp_file" "$output_file"
                    echo -e "${GREEN}✓ DOCX file saved to: $output_file${NC}"
                else
                    # Not a valid DOCX, might be an error message
                    echo -e "${RED}✗ Downloaded file is not a valid DOCX${NC}"
                    if [ -f "$temp_file" ]; then
                        echo -e "${YELLOW}Response content (first 500 chars):${NC}"
                        head -c 500 "$temp_file" | cat
                        echo ""
                        rm -f "$temp_file"
                    fi
                fi
            else
                echo -e "${RED}✗ Failed to download DOCX file (HTTP $actual_http_code)${NC}"
                if [ -f "$temp_file" ]; then
                    echo -e "${YELLOW}Response content:${NC}"
                    head -c 500 "$temp_file" | cat
                    echo ""
                    rm -f "$temp_file"
                fi
            fi
        else
            echo -e "${YELLOW}Please note the exam ID from above and download manually using:${NC}"
            echo "  curl -o exam.docx ${API_BASE_URL}/exams/<EXAM_ID>/download/docx"
        fi
    else
        echo -e "${RED}✗ Failed to save exam (HTTP $http_code)${NC}"
        echo "$body"
    fi
    
    echo ""
    read -p "Press Enter to return to menu..."
}

# Main menu loop
main() {
    while true; do
        clear
        print_header
        
        if ! check_api; then
            echo ""
            read -p "Press Enter to retry or Ctrl+C to exit..."
            continue
        fi
        
        echo "Select an option:"
        echo ""
        echo "  1. TẢI TÀI LIỆU"
        echo "  2. DANH SÁCH TÀI LIỆU ĐÃ UPLOAD"
        echo "  3. TẠO ĐỀ THI"
        echo "  0. Exit"
        echo ""
        
        read -p "Enter your choice (0-3): " choice
        
        case $choice in
            1)
                upload_document
                ;;
            2)
                list_documents
                ;;
            3)
                generate_exam
                ;;
            0)
                echo "Goodbye!"
                exit 0
                ;;
            *)
                echo -e "${RED}Invalid choice. Please try again.${NC}"
                sleep 1
                ;;
        esac
    done
}

# Run main function
main

