# Military Exam Generator

A military exam generation application that extracts information from PDF and DOC files, stores them in a vector database, and uses local AI (Ollama) to generate exam questions.

## Tech Stack

- **Backend**: Java, Spring Boot, Spring AI
- **Frontend**: React.js, Vite
- **Database**: PostgreSQL with pgvector extension
- **AI**: Ollama (local)
- **Containerization**: Docker

## Project Structure

```
military-exam/
├── backend/          # Spring Boot backend
├── frontend/         # React + Vite frontend
├── docker-compose.yml
└── README.md
```

## Prerequisites

- Docker and Docker Compose
- Ollama installed locally with a Vietnamese language model

## Getting Started

1. Start the services:
   ```bash
   docker-compose up -d
   ```

2. Ensure Ollama is running locally with a model (e.g., `llama3` or `mistral`)

3. Access the application:
   - Frontend: http://localhost:3000
   - Backend API: http://localhost:8080

## Features

- Upload PDF and DOC files
- Extract and chunk documents
- Store in vector database (pgvector)
- Generate exams with different question types:
  - Single choice
  - Multiple choice
  - True/False
  - Essay
- All in Vietnamese language

