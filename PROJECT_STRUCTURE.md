# Project Structure

## Overview

This is a military exam generation application that uses AI (Ollama) to create exams from uploaded documents.

## Directory Structure

```
military-exam/
├── backend/                    # Spring Boot backend
│   ├── src/
│   │   └── main/
│   │       ├── java/com/military/exam/
│   │       │   ├── config/          # Configuration classes
│   │       │   ├── controller/        # REST controllers
│   │       │   ├── dto/             # Data transfer objects
│   │       │   ├── entity/          # JPA entities
│   │       │   ├── repository/      # JPA repositories
│   │       │   └── service/         # Business logic
│   │       └── resources/
│   │           └── application.properties
│   ├── Dockerfile
│   └── pom.xml
│
├── frontend/                   # React + Vite frontend
│   ├── src/
│   │   ├── components/         # React components
│   │   ├── services/           # API services
│   │   ├── App.jsx
│   │   └── main.jsx
│   ├── Dockerfile
│   ├── nginx.conf
│   ├── package.json
│   └── vite.config.js
│
├── docker-compose.yml          # Docker orchestration
├── README.md
├── SETUP.md
└── .gitignore
```

## Key Components

### Backend

1. **DocumentService**: Handles file upload, text extraction (PDF/DOC), chunking, and vector storage
2. **ExamService**: Generates exams using RAG (Retrieval Augmented Generation) with Ollama
3. **DocumentController**: REST API for document management
4. **ExamController**: REST API for exam generation
5. **VectorStoreConfig**: Configures PostgreSQL with pgvector for embeddings

### Frontend

1. **DocumentUpload**: Component for uploading and viewing documents
2. **ExamGenerator**: Component for generating exams with form inputs
3. **api.js**: Service layer for API calls

## API Endpoints

### Documents
- `POST /api/documents/upload` - Upload a document
- `GET /api/documents` - Get all documents
- `GET /api/documents/{id}` - Get document by ID

### Exams
- `POST /api/exams/generate` - Generate an exam
- `GET /api/exams` - Get all exams
- `GET /api/exams/{id}` - Get exam by ID

## Data Flow

1. User uploads PDF/DOC → Backend extracts text → Chunks document → Stores in vector DB
2. User selects document → Enters exam parameters → Backend retrieves relevant chunks → Sends to Ollama → Returns JSON exam

## Technologies

- **Backend**: Java 17, Spring Boot 3.2, Spring AI, PostgreSQL, pgvector
- **Frontend**: React 18, Vite, Axios
- **AI**: Ollama (local)
- **Containerization**: Docker, Docker Compose

