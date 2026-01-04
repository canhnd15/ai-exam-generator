# PowerShell version of exams script for Windows
# This script provides the same functionality as exams.sh but for Windows PowerShell

# Configuration
# Default backend URL - can be overridden with BACKEND_URL or API_BASE_URL environment variable
$BACKEND_URL = if ($env:BACKEND_URL) { $env:BACKEND_URL } else { "http://localhost:8080" }
$API_BASE_URL = if ($env:API_BASE_URL) { 
    $env:API_BASE_URL 
} else { 
    "$BACKEND_URL/api" 
}

# Ensure API_BASE_URL is always a full URL
if (-not $API_BASE_URL -match '^https?://') {
    # If it doesn't start with http:// or https://, prepend http://localhost:8080
    if ($API_BASE_URL.StartsWith('/')) {
        $API_BASE_URL = "http://localhost:8080$API_BASE_URL"
    } else {
        $API_BASE_URL = "http://localhost:8080/$API_BASE_URL"
    }
}

$DOCUMENTS_DIR = if ($env:DOCUMENTS_DIR) { $env:DOCUMENTS_DIR } else { "..\documents" }
$GENERATED_EXAM_DIR = if ($env:GENERATED_EXAM_DIR) { $env:GENERATED_EXAM_DIR } else { "..\generated-exam" }

# Function to print header
function Print-Header {
    Write-Host "========================================" -ForegroundColor Blue
    Write-Host "  Military Exam Management Script" -ForegroundColor Blue
    Write-Host "========================================" -ForegroundColor Blue
    Write-Host ""
}

# Function to check API connection
function Test-ApiConnection {
    try {
        $response = Invoke-WebRequest -Uri "$API_BASE_URL/documents" -Method GET -UseBasicParsing -ErrorAction Stop
        return $true
    } catch {
        Write-Host "Error: Cannot connect to backend API at $API_BASE_URL" -ForegroundColor Red
        Write-Host "Please make sure the backend service is running." -ForegroundColor Yellow
        return $false
    }
}

# Function to upload document
function Upload-Document {
    Write-Host "=== TẢI TÀI LIỆU ===" -ForegroundColor Green
    Write-Host ""
    
    # Check if documents directory exists
    if (-not (Test-Path $DOCUMENTS_DIR)) {
        Write-Host "Documents directory not found: $DOCUMENTS_DIR" -ForegroundColor Yellow
        Write-Host "Creating directory..." -ForegroundColor Yellow
        New-Item -ItemType Directory -Path $DOCUMENTS_DIR -Force | Out-Null
    }
    
    # List available documents
    Write-Host "Available documents in $DOCUMENTS_DIR:"
    Write-Host ""
    
    $files = Get-ChildItem -Path $DOCUMENTS_DIR -File | Where-Object { 
        $_.Extension -match '\.(pdf|doc|docx)$' 
    } | Sort-Object Name
    
    if ($files.Count -eq 0) {
        Write-Host "No PDF, DOC, or DOCX files found in $DOCUMENTS_DIR" -ForegroundColor Red
        Write-Host ""
        Read-Host "Press Enter to return to menu"
        return
    }
    
    # Display files with numbers
    Write-Host "Select a document to upload:" -ForegroundColor Blue
    $index = 1
    foreach ($file in $files) {
        Write-Host "  $index. $($file.Name)"
        $index++
    }
    Write-Host "  0. Cancel"
    Write-Host ""
    
    $choice = Read-Host "Enter your choice (0-$($files.Count))"
    
    if ($choice -eq "0" -or [string]::IsNullOrWhiteSpace($choice)) {
        Write-Host "Cancelled."
        return
    }
    
    # Validate choice
    if (-not ($choice -match '^\d+$') -or [int]$choice -lt 1 -or [int]$choice -gt $files.Count) {
        Write-Host "Invalid choice." -ForegroundColor Red
        Read-Host "Press Enter to return to menu"
        return
    }
    
    $selectedFile = $files[[int]$choice - 1]
    Write-Host ""
    Write-Host "Uploading: $($selectedFile.Name)" -ForegroundColor Yellow
    Write-Host "Please wait..."
    
    # Upload file
    try {
        $form = @{
            file = Get-Item -Path $selectedFile.FullName
        }
        $response = Invoke-RestMethod -Uri "$API_BASE_URL/documents/upload" -Method POST -Form $form
        
        Write-Host "✓ Upload successful!" -ForegroundColor Green
        Write-Host "  Document ID: $($response.id)"
        Write-Host "  File name: $($response.originalFileName)"
    } catch {
        Write-Host "✗ Upload failed: $($_.Exception.Message)" -ForegroundColor Red
        if ($_.ErrorDetails.Message) {
            $errorObj = $_.ErrorDetails.Message | ConvertFrom-Json
            Write-Host "  $($errorObj.message)" -ForegroundColor Red
        }
    }
    
    Write-Host ""
    Read-Host "Press Enter to return to menu"
}

# Function to list documents
function List-Documents {
    Write-Host "=== DANH SÁCH TÀI LIỆU ĐÃ UPLOAD ===" -ForegroundColor Green
    Write-Host ""
    
    Write-Host "Fetching documents..."
    try {
        $response = Invoke-RestMethod -Uri "$API_BASE_URL/documents" -Method GET
        
        if ($response.Count -eq 0) {
            Write-Host "No documents found." -ForegroundColor Yellow
        } else {
            Write-Host "Found $($response.Count) document(s):" -ForegroundColor Blue
            Write-Host ""
            Write-Host "ID   Name                    Type" -ForegroundColor Blue
            Write-Host "----------------------------------------"
            foreach ($doc in $response) {
                Write-Host "$($doc.id)   $($doc.originalFileName)   $($doc.fileType)"
            }
        }
    } catch {
        Write-Host "Error fetching documents: $($_.Exception.Message)" -ForegroundColor Red
    }
    
    Write-Host ""
    Read-Host "Press Enter to return to menu"
}

# Function to select document
function Select-Document {
    Write-Host "Fetching documents..."
    try {
        $response = Invoke-RestMethod -Uri "$API_BASE_URL/documents" -Method GET
        
        if ($response.Count -eq 0) {
            Write-Host "No documents found. Please upload a document first." -ForegroundColor Red
            return $null
        }
        
        Write-Host ""
        Write-Host "Available documents:" -ForegroundColor Blue
        Write-Host ""
        Write-Host "ID   Name                    Type" -ForegroundColor Blue
        Write-Host "----------------------------------------"
        foreach ($doc in $response) {
            Write-Host "$($doc.id)   $($doc.originalFileName)   $($doc.fileType)"
        }
        Write-Host ""
        
        $docId = Read-Host "Enter document ID"
        
        # Validate document exists
        $doc = $response | Where-Object { $_.id -eq [long]$docId }
        if (-not $doc) {
            Write-Host "Invalid document ID." -ForegroundColor Red
            return $null
        }
        
        return $docId
    } catch {
        Write-Host "Error fetching documents: $($_.Exception.Message)" -ForegroundColor Red
        return $null
    }
}

# Function to generate exam
function Generate-Exam {
    Write-Host "=== TẠO ĐỀ THI ===" -ForegroundColor Green
    Write-Host ""
    
    # Select document
    $docId = Select-Document
    if (-not $docId) {
        Write-Host "Cancelled."
        Read-Host "Press Enter to return to menu"
        return
    }
    
    # Get exam name
    Write-Host ""
    $examName = Read-Host "Enter exam name"
    if ([string]::IsNullOrWhiteSpace($examName)) {
        Write-Host "Exam name is required." -ForegroundColor Red
        Read-Host "Press Enter to return to menu"
        return
    }
    
    # Get question counts
    Write-Host ""
    Write-Host "Enter number of questions for each type:"
    $singleCount = Read-Host "  Single choice questions"
    $multipleCount = Read-Host "  Multiple choice questions"
    $truefalseCount = Read-Host "  True/False questions"
    $essayCount = Read-Host "  Essay questions"
    
    # Validate inputs
    $singleCount = if ([string]::IsNullOrWhiteSpace($singleCount)) { 0 } else { [int]$singleCount }
    $multipleCount = if ([string]::IsNullOrWhiteSpace($multipleCount)) { 0 } else { [int]$multipleCount }
    $truefalseCount = if ([string]::IsNullOrWhiteSpace($truefalseCount)) { 0 } else { [int]$truefalseCount }
    $essayCount = if ([string]::IsNullOrWhiteSpace($essayCount)) { 0 } else { [int]$essayCount }
    
    $total = $singleCount + $multipleCount + $truefalseCount + $essayCount
    
    if ($total -eq 0) {
        Write-Host "At least one question type must have a count greater than 0." -ForegroundColor Red
        Read-Host "Press Enter to return to menu"
        return
    }
    
    Write-Host ""
    Write-Host "Generating exam with:" -ForegroundColor Yellow
    Write-Host "  Document ID: $docId"
    Write-Host "  Exam name: $examName"
    Write-Host "  Single choice: $singleCount"
    Write-Host "  Multiple choice: $multipleCount"
    Write-Host "  True/False: $truefalseCount"
    Write-Host "  Essay: $essayCount"
    Write-Host "  Total: $total"
    Write-Host ""
    Write-Host "This may take a while. Please wait..."
    Write-Host ""
    
    # Generate questions by type
    $allQuestions = @()
    $existingQuestions = @()
    
    # Generate single choice questions
    if ($singleCount -gt 0) {
        Write-Host "Generating $singleCount single choice question(s)..." -ForegroundColor Yellow
        try {
            $body = @{
                documentId = [long]$docId
                examName = $examName
                questionType = "SINGLE_CHOICE"
                count = $singleCount
                existingQuestions = $existingQuestions
            } | ConvertTo-Json -Depth 10
            
            $response = Invoke-RestMethod -Uri "$API_BASE_URL/exams/generate-question-type" -Method POST -Body $body -ContentType "application/json"
            $allQuestions += $response
            $existingQuestions += $response
            Write-Host "✓ Generated $singleCount single choice question(s)" -ForegroundColor Green
        } catch {
            Write-Host "✗ Failed to generate single choice questions: $($_.Exception.Message)" -ForegroundColor Red
            Read-Host "Press Enter to return to menu"
            return
        }
    }
    
    # Generate multiple choice questions
    if ($multipleCount -gt 0) {
        Write-Host "Generating $multipleCount multiple choice question(s)..." -ForegroundColor Yellow
        try {
            $body = @{
                documentId = [long]$docId
                examName = $examName
                questionType = "MULTIPLE_CHOICE"
                count = $multipleCount
                existingQuestions = $existingQuestions
            } | ConvertTo-Json -Depth 10
            
            $response = Invoke-RestMethod -Uri "$API_BASE_URL/exams/generate-question-type" -Method POST -Body $body -ContentType "application/json"
            $allQuestions += $response
            $existingQuestions += $response
            Write-Host "✓ Generated $multipleCount multiple choice question(s)" -ForegroundColor Green
        } catch {
            Write-Host "✗ Failed to generate multiple choice questions: $($_.Exception.Message)" -ForegroundColor Red
            Read-Host "Press Enter to return to menu"
            return
        }
    }
    
    # Generate true/false questions
    if ($truefalseCount -gt 0) {
        Write-Host "Generating $truefalseCount true/false question(s)..." -ForegroundColor Yellow
        try {
            $body = @{
                documentId = [long]$docId
                examName = $examName
                questionType = "TRUE_FALSE"
                count = $truefalseCount
                existingQuestions = $existingQuestions
            } | ConvertTo-Json -Depth 10
            
            $response = Invoke-RestMethod -Uri "$API_BASE_URL/exams/generate-question-type" -Method POST -Body $body -ContentType "application/json"
            $allQuestions += $response
            $existingQuestions += $response
            Write-Host "✓ Generated $truefalseCount true/false question(s)" -ForegroundColor Green
        } catch {
            Write-Host "✗ Failed to generate true/false questions: $($_.Exception.Message)" -ForegroundColor Red
            Read-Host "Press Enter to return to menu"
            return
        }
    }
    
    # Generate essay questions
    if ($essayCount -gt 0) {
        Write-Host "Generating $essayCount essay question(s)..." -ForegroundColor Yellow
        try {
            $body = @{
                documentId = [long]$docId
                examName = $examName
                questionType = "ESSAY"
                count = $essayCount
                existingQuestions = $existingQuestions
            } | ConvertTo-Json -Depth 10
            
            $response = Invoke-RestMethod -Uri "$API_BASE_URL/exams/generate-question-type" -Method POST -Body $body -ContentType "application/json"
            $allQuestions += $response
            $existingQuestions += $response
            Write-Host "✓ Generated $essayCount essay question(s)" -ForegroundColor Green
        } catch {
            Write-Host "✗ Failed to generate essay questions: $($_.Exception.Message)" -ForegroundColor Red
            Read-Host "Press Enter to return to menu"
            return
        }
    }
    
    # Save exam
    Write-Host ""
    Write-Host "Saving exam..." -ForegroundColor Yellow
    
    try {
        $saveRequest = @{
            examRequest = @{
                documentId = [long]$docId
                examName = $examName
                totalQuestions = $total
                singleChoiceCount = $singleCount
                multipleChoiceCount = $multipleCount
                trueFalseCount = $truefalseCount
                essayCount = $essayCount
            }
            questions = $allQuestions
        } | ConvertTo-Json -Depth 10
        
        $response = Invoke-RestMethod -Uri "$API_BASE_URL/exams/save-exam" -Method POST -Body $saveRequest -ContentType "application/json"
        
        Write-Host "✓ Exam saved successfully!" -ForegroundColor Green
        Write-Host "  Exam ID: $($response.id)"
        
        # Download DOCX file
        Write-Host ""
        Write-Host "Downloading DOCX file..." -ForegroundColor Yellow
        
        # Create generated-exam directory if it doesn't exist
        if (-not (Test-Path $GENERATED_EXAM_DIR)) {
            New-Item -ItemType Directory -Path $GENERATED_EXAM_DIR -Force | Out-Null
        }
        
        # Sanitize exam name for filename
        $safeName = $examName -replace '[^a-zA-Z0-9]', '_'
        # Generate timestamp in format: yyyyMMdd_HHmmss
        $currentTime = Get-Date -Format "yyyyMMdd_HHmmss"
        $outputFile = Join-Path $GENERATED_EXAM_DIR "${safeName}_${currentTime}.docx"
        
        Invoke-WebRequest -Uri "$API_BASE_URL/exams/$($response.id)/download/docx" -OutFile $outputFile
        
        if (Test-Path $outputFile) {
            Write-Host "✓ DOCX file saved to: $outputFile" -ForegroundColor Green
        } else {
            Write-Host "✗ Failed to download DOCX file" -ForegroundColor Red
        }
    } catch {
        Write-Host "✗ Failed to save exam: $($_.Exception.Message)" -ForegroundColor Red
        if ($_.ErrorDetails.Message) {
            Write-Host $_.ErrorDetails.Message -ForegroundColor Red
        }
    }
    
    Write-Host ""
    Read-Host "Press Enter to return to menu"
}

# Main menu loop
function Main {
    while ($true) {
        Clear-Host
        Print-Header
        
        if (-not (Test-ApiConnection)) {
            Write-Host ""
            Read-Host "Press Enter to retry or Ctrl+C to exit"
            continue
        }
        
        Write-Host "Select an option:"
        Write-Host ""
        Write-Host "  1. TẢI TÀI LIỆU"
        Write-Host "  2. DANH SÁCH TÀI LIỆU ĐÃ UPLOAD"
        Write-Host "  3. TẠO ĐỀ THI"
        Write-Host "  0. Exit"
        Write-Host ""
        
        $choice = Read-Host "Enter your choice (0-3)"
        
        switch ($choice) {
            "1" { Upload-Document }
            "2" { List-Documents }
            "3" { Generate-Exam }
            "0" {
                Write-Host "Goodbye!"
                exit 0
            }
            default {
                Write-Host "Invalid choice. Please try again." -ForegroundColor Red
                Start-Sleep -Seconds 1
            }
        }
    }
}

# Run main function
Main

