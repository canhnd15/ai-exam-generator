import { useState, useEffect } from 'react'
import { documentService, examService } from '../services/api'
import './ExamGenerator.css'

function ExamGenerator() {
  const [documents, setDocuments] = useState([])
  const [selectedDocumentId, setSelectedDocumentId] = useState('')
  const [examName, setExamName] = useState('')
  const [totalQuestions, setTotalQuestions] = useState(10)
  const [singleChoiceCount, setSingleChoiceCount] = useState(0)
  const [multipleChoiceCount, setMultipleChoiceCount] = useState(0)
  const [trueFalseCount, setTrueFalseCount] = useState(0)
  const [essayCount, setEssayCount] = useState(0)
  const [generating, setGenerating] = useState(false)
  const [message, setMessage] = useState({ type: '', text: '' })
  const [generatedExam, setGeneratedExam] = useState(null)

  useEffect(() => {
    loadDocuments()
  }, [])

  useEffect(() => {
    const total = singleChoiceCount + multipleChoiceCount + trueFalseCount + essayCount
    if (total !== totalQuestions && totalQuestions > 0) {
      setMessage({
        type: 'warning',
        text: `Tổng số câu hỏi từng loại (${total}) không khớp với tổng số câu hỏi (${totalQuestions})`,
      })
    } else {
      setMessage({ type: '', text: '' })
    }
  }, [singleChoiceCount, multipleChoiceCount, trueFalseCount, essayCount, totalQuestions])

  const loadDocuments = async () => {
    try {
      const docs = await documentService.getAllDocuments()
      setDocuments(docs)
      if (docs.length > 0 && !selectedDocumentId) {
        setSelectedDocumentId(docs[0].id.toString())
      }
    } catch (error) {
      console.error('Error loading documents:', error)
      setMessage({ type: 'error', text: 'Lỗi khi tải danh sách tài liệu' })
    }
  }

  const handleGenerate = async () => {
    const total = singleChoiceCount + multipleChoiceCount + trueFalseCount + essayCount
    if (total !== totalQuestions) {
      setMessage({
        type: 'error',
        text: 'Tổng số câu hỏi từng loại phải bằng tổng số câu hỏi',
      })
      return
    }

    if (!selectedDocumentId) {
      setMessage({ type: 'error', text: 'Vui lòng chọn tài liệu' })
      return
    }

    if (!examName.trim()) {
      setMessage({ type: 'error', text: 'Vui lòng nhập tên đề thi' })
      return
    }

    setGenerating(true)
    setMessage({ type: '', text: '' })
    setGeneratedExam(null)

    try {
      const request = {
        documentId: parseInt(selectedDocumentId),
        examName: examName.trim(),
        totalQuestions,
        singleChoiceCount,
        multipleChoiceCount,
        trueFalseCount,
        essayCount,
      }

      const result = await examService.generateExam(request)
      setGeneratedExam(result)
      setMessage({ type: 'success', text: 'Tạo đề thi thành công!' })
    } catch (error) {
      setMessage({
        type: 'error',
        text: error.response?.data || 'Lỗi khi tạo đề thi',
      })
    } finally {
      setGenerating(false)
    }
  }

  const renderExamContent = () => {
    if (!generatedExam || !generatedExam.examContent) return null

    try {
      let questions
      const examContent = generatedExam.examContent
      
      // Check if examContent is already an object/array
      if (typeof examContent === 'object' && examContent !== null) {
        questions = Array.isArray(examContent) 
          ? examContent 
          : [examContent]
      } else if (typeof examContent === 'string') {
        // Clean JSON response (remove markdown code blocks if present)
        let cleanedJson = examContent.trim()
        
        // Remove markdown code blocks
        if (cleanedJson.startsWith('```json')) {
          cleanedJson = cleanedJson.substring(7)
        }
        if (cleanedJson.startsWith('```')) {
          cleanedJson = cleanedJson.substring(3)
        }
        if (cleanedJson.endsWith('```')) {
          cleanedJson = cleanedJson.substring(0, cleanedJson.length - 3)
        }
        cleanedJson = cleanedJson.trim()
        
        // Try to find JSON array in the string if it's wrapped in text
        const jsonMatch = cleanedJson.match(/\[[\s\S]*\]/)
        if (jsonMatch) {
          cleanedJson = jsonMatch[0]
        }
        
        questions = JSON.parse(cleanedJson)
      } else {
        throw new Error(`Unexpected examContent type: ${typeof examContent}`)
      }
      
      if (!Array.isArray(questions)) {
        console.error('Parsed content is not an array:', questions)
        return <p>Lỗi: Dữ liệu không đúng định dạng</p>
      }
      
      return (
        <div className="exam-content">
          <h3>Nội dung đề thi: {generatedExam.examName}</h3>
          {questions.map((q, index) => (
            <div key={index} className="question-card">
              <div className="question-header">
                <span className="question-number">Câu {index + 1}</span>
                <span className="question-type">{q.type}</span>
              </div>
              <p className="question-text">{q.question}</p>
              {q.options && (
                <div className="options">
                  {Object.entries(q.options).map(([key, value]) => (
                    <div key={key} className="option">
                      <strong>{key}:</strong> {value}
                    </div>
                  ))}
                </div>
              )}
              {q.correctAnswer && (
                <div className="correct-answer">
                  <strong>Đáp án đúng:</strong>{' '}
                  {Array.isArray(q.correctAnswer)
                    ? q.correctAnswer.join(', ')
                    : q.correctAnswer}
                </div>
              )}
            </div>
          ))}
        </div>
      )
    } catch (error) {
      console.error('Error parsing exam content:', error)
      console.error('Raw content:', generatedExam.examContent)
      return (
        <div>
          <p style={{ color: 'red' }}>Lỗi khi hiển thị đề thi: {error.message}</p>
          <details>
            <summary>Xem nội dung thô</summary>
            <pre style={{ 
              background: '#f5f5f5', 
              padding: '10px', 
              overflow: 'auto',
              maxHeight: '400px',
              fontSize: '12px'
            }}>
              {generatedExam.examContent}
            </pre>
          </details>
        </div>
      )
    }
  }

  return (
    <div className="exam-generator">
      <div className="form-section">
        <h2>Tạo Đề Thi Mới</h2>
        <div className="form-grid">
          <div className="form-group">
            <label>Chọn Tài Liệu *</label>
            <select
              value={selectedDocumentId}
              onChange={(e) => setSelectedDocumentId(e.target.value)}
              className="form-control"
            >
              <option value="">-- Chọn tài liệu --</option>
              {documents.map((doc) => (
                <option key={doc.id} value={doc.id}>
                  {doc.originalFileName}
                </option>
              ))}
            </select>
          </div>

          <div className="form-group">
            <label>Tên Đề Thi *</label>
            <input
              type="text"
              value={examName}
              onChange={(e) => setExamName(e.target.value)}
              placeholder="Nhập tên đề thi"
              className="form-control"
            />
          </div>

          <div className="form-group">
            <label>Tổng Số Câu Hỏi *</label>
            <input
              type="number"
              value={totalQuestions}
              onChange={(e) => setTotalQuestions(parseInt(e.target.value) || 0)}
              min="1"
              className="form-control"
            />
          </div>

          <div className="form-group">
            <label>Số Câu Trắc Nghiệm Một Lựa Chọn</label>
            <input
              type="number"
              value={singleChoiceCount}
              onChange={(e) => setSingleChoiceCount(parseInt(e.target.value) || 0)}
              min="0"
              className="form-control"
            />
          </div>

          <div className="form-group">
            <label>Số Câu Trắc Nghiệm Nhiều Lựa Chọn</label>
            <input
              type="number"
              value={multipleChoiceCount}
              onChange={(e) => setMultipleChoiceCount(parseInt(e.target.value) || 0)}
              min="0"
              className="form-control"
            />
          </div>

          <div className="form-group">
            <label>Số Câu Đúng/Sai</label>
            <input
              type="number"
              value={trueFalseCount}
              onChange={(e) => setTrueFalseCount(parseInt(e.target.value) || 0)}
              min="0"
              className="form-control"
            />
          </div>

          <div className="form-group">
            <label>Số Câu Tự Luận</label>
            <input
              type="number"
              value={essayCount}
              onChange={(e) => setEssayCount(parseInt(e.target.value) || 0)}
              min="0"
              className="form-control"
            />
          </div>
        </div>

        {message.text && (
          <div className={`message ${message.type}`}>{message.text}</div>
        )}

        <button
          onClick={handleGenerate}
          disabled={generating}
          className="generate-button"
        >
          {generating ? 'Đang tạo đề thi...' : 'Tạo Đề Thi'}
        </button>
      </div>

      {generatedExam && (
        <div className="result-section">
          <h2>Đề Thi Đã Tạo</h2>
          {renderExamContent()}
        </div>
      )}
    </div>
  )
}

export default ExamGenerator

