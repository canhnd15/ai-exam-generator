import axios from 'axios'

const API_BASE_URL = 'http://localhost:8080/api'

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
})

export const documentService = {
  uploadDocument: async (file) => {
    const formData = new FormData()
    formData.append('file', file)
    const response = await api.post('/documents/upload', formData, {
      headers: {
        'Content-Type': 'multipart/form-data',
      },
    })
    return response.data
  },

  getAllDocuments: async () => {
    const response = await api.get('/documents')
    return response.data
  },

  getDocumentById: async (id) => {
    const response = await api.get(`/documents/${id}`)
    return response.data
  },
}

export const examService = {
  generateExam: async (request) => {
    const response = await api.post('/exams/generate', request)
    return response.data
  },

  getAllExams: async () => {
    const response = await api.get('/exams')
    return response.data
  },

  getExamById: async (id) => {
    const response = await api.get(`/exams/${id}`)
    return response.data
  },
}

export default api

