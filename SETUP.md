# Setup Instructions

## Prerequisites

1. **Docker and Docker Compose** - Install Docker Desktop or Docker Engine
2. **Ollama** - Install Ollama locally and pull a Vietnamese language model

### Installing Ollama

1. Download and install Ollama from https://ollama.ai
2. Pull a model that supports Vietnamese (recommended: llama3, mistral, or qwen)
   ```bash
   ollama pull llama3
   ```
3. Ensure Ollama is running on `http://localhost:11434`

## Running the Application

### Option 1: Using Docker Compose (Recommended)

1. Start all services:
   ```bash
   docker-compose up -d
   ```

2. Check logs:
   ```bash
   docker-compose logs -f
   ```

3. Access the application:
   - Frontend: http://localhost:3000
   - Backend API: http://localhost:8080

### Option 2: Running Locally

#### Backend

1. Navigate to backend directory:
   ```bash
   cd backend
   ```

2. Build with Maven:
   ```bash
   mvn clean package
   ```

3. Run the application:
   ```bash
   java -jar target/exam-generator-1.0.0.jar
   ```

   Or use Maven:
   ```bash
   mvn spring-boot:run
   ```

#### Frontend

1. Navigate to frontend directory:
   ```bash
   cd frontend
   ```

2. Install dependencies:
   ```bash
   npm install
   ```

3. Run development server:
   ```bash
   npm run dev
   ```

## Configuration

### Backend Configuration

Edit `backend/src/main/resources/application.properties`:

- Database connection (if running locally)
- Ollama model name (default: llama3)
- File upload directory
- Chunk size and overlap

### Frontend Configuration

Edit `frontend/src/services/api.js` to change the API base URL if needed.

## Troubleshooting

### Ollama Connection Issues

- Ensure Ollama is running: `ollama list`
- Check if the model is available: `ollama show llama3`
- Verify Ollama is accessible at http://localhost:11434

### Database Issues

- Ensure PostgreSQL container is running: `docker-compose ps`
- Check database logs: `docker-compose logs postgres`
- Reset database: `docker-compose down -v` (WARNING: deletes all data)

### Port Conflicts

- Change ports in `docker-compose.yml` if 3000, 8080, or 5432 are already in use

## Notes

- The application requires Ollama to be running locally (not in Docker) to access the AI model
- First-time document upload may take time as it processes and chunks the document
- Exam generation depends on the quality of the AI model and the document content

