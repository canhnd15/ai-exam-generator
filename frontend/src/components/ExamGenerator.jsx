import { useState, useEffect } from 'react'
import { documentService, examService } from '../services/api'
import './ExamGenerator.css'

function ExamGenerator() {
  const [documents, setDocuments] = useState([])
  const [selectedDocumentId, setSelectedDocumentId] = useState('')
  const [examName, setExamName] = useState('')
  const [totalQuestions, setTotalQuestions] = useState('10')
  const [singleChoiceCount, setSingleChoiceCount] = useState('0')
  const [multipleChoiceCount, setMultipleChoiceCount] = useState('0')
  const [trueFalseCount, setTrueFalseCount] = useState('0')
  const [essayCount, setEssayCount] = useState('0')
  const [generating, setGenerating] = useState(false)
  const [message, setMessage] = useState({ type: '', text: '' })
  const [generatedExam, setGeneratedExam] = useState(null)
  const [elapsedTime, setElapsedTime] = useState(0)
  const [startTime, setStartTime] = useState(null)
  const [totalGenerationTime, setTotalGenerationTime] = useState(null)
  const [questionsByType, setQuestionsByType] = useState({
    SINGLE_CHOICE: [],
    MULTIPLE_CHOICE: [],
    TRUE_FALSE: [],
    ESSAY: []
  })
  const [completedTypes, setCompletedTypes] = useState(new Set())
  const [downloading, setDownloading] = useState(null) // null, 'pdf', or 'docx'
  
  // Helper function to get numeric value (0 if empty)
  const getNumericValue = (value) => {
    const num = parseInt(value) || 0
    return num < 0 ? 0 : num
  }
  
  // Helper function to handle number input changes
  const handleNumberChange = (value, setter) => {
    // Allow empty string or numbers only
    if (value === '' || /^\d+$/.test(value)) {
      setter(value)
    }
  }

  useEffect(() => {
    loadDocuments()
  }, [])

  useEffect(() => {
    const total = getNumericValue(singleChoiceCount) + 
                  getNumericValue(multipleChoiceCount) + 
                  getNumericValue(trueFalseCount) + 
                  getNumericValue(essayCount)
    const totalQ = getNumericValue(totalQuestions)
    if (total !== totalQ && totalQ > 0) {
      setMessage({
        type: 'warning',
        text: `Tổng số câu hỏi từng loại (${total}) không khớp với tổng số câu hỏi (${totalQ})`,
      })
    } else {
      setMessage({ type: '', text: '' })
    }
  }, [singleChoiceCount, multipleChoiceCount, trueFalseCount, essayCount, totalQuestions])

  // Timer effect
  useEffect(() => {
    let interval = null
    if (generating && startTime) {
      interval = setInterval(() => {
        const elapsed = Math.floor((Date.now() - startTime) / 1000)
        setElapsedTime(elapsed)
      }, 1000)
    } else {
      setElapsedTime(0)
    }
    return () => {
      if (interval) {
        clearInterval(interval)
      }
    }
  }, [generating, startTime])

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
    const totalQ = getNumericValue(totalQuestions)
    const single = getNumericValue(singleChoiceCount)
    const multiple = getNumericValue(multipleChoiceCount)
    const trueFalse = getNumericValue(trueFalseCount)
    const essay = getNumericValue(essayCount)
    const total = single + multiple + trueFalse + essay
    
    if (total !== totalQ) {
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
    setElapsedTime(0)
    setTotalGenerationTime(null)
    setQuestionsByType({
      SINGLE_CHOICE: [],
      MULTIPLE_CHOICE: [],
      TRUE_FALSE: [],
      ESSAY: []
    })
    setCompletedTypes(new Set())
    
    // Capture start time in local variable to avoid closure issues
    const generationStartTime = Date.now()
    setStartTime(generationStartTime)

    try {
      const docId = parseInt(selectedDocumentId)
      const examNameValue = examName.trim()
      const allQuestions = []
      
      const typeLabels = {
        SINGLE_CHOICE: 'câu hỏi 1 đáp án',
        MULTIPLE_CHOICE: 'câu hỏi nhiều đáp án',
        TRUE_FALSE: 'câu hỏi đúng/sai',
        ESSAY: 'câu hỏi tự luận'
      }

      // Generate single choice questions
      if (single > 0) {
        const singleQuestions = await examService.generateQuestionType(
          docId, examNameValue, 'SINGLE_CHOICE', single, allQuestions
        )
        allQuestions.push(...singleQuestions)
        setQuestionsByType(prev => ({ ...prev, SINGLE_CHOICE: singleQuestions }))
        setCompletedTypes(prev => new Set([...prev, 'SINGLE_CHOICE']))
        setMessage({ type: 'success', text: `${single} ${typeLabels.SINGLE_CHOICE} đã tạo xong` })
      }

      // Generate multiple choice questions
      if (multiple > 0) {
        const multipleQuestions = await examService.generateQuestionType(
          docId, examNameValue, 'MULTIPLE_CHOICE', multiple, allQuestions
        )
        allQuestions.push(...multipleQuestions)
        setQuestionsByType(prev => ({ ...prev, MULTIPLE_CHOICE: multipleQuestions }))
        setCompletedTypes(prev => new Set([...prev, 'MULTIPLE_CHOICE']))
        setMessage({ type: 'success', text: `${multiple} ${typeLabels.MULTIPLE_CHOICE} đã tạo xong` })
      }

      // Generate true/false questions
      if (trueFalse > 0) {
        const trueFalseQuestions = await examService.generateQuestionType(
          docId, examNameValue, 'TRUE_FALSE', trueFalse, allQuestions
        )
        allQuestions.push(...trueFalseQuestions)
        setQuestionsByType(prev => ({ ...prev, TRUE_FALSE: trueFalseQuestions }))
        setCompletedTypes(prev => new Set([...prev, 'TRUE_FALSE']))
        setMessage({ type: 'success', text: `${trueFalse} ${typeLabels.TRUE_FALSE} đã tạo xong` })
      }

      // Generate essay questions
      if (essay > 0) {
        const essayQuestions = await examService.generateQuestionType(
          docId, examNameValue, 'ESSAY', essay, allQuestions
        )
        allQuestions.push(...essayQuestions)
        setQuestionsByType(prev => ({ ...prev, ESSAY: essayQuestions }))
        setCompletedTypes(prev => new Set([...prev, 'ESSAY']))
        setMessage({ type: 'success', text: `${essay} ${typeLabels.ESSAY} đã tạo xong` })
      }

      // Now save the complete exam with the generated questions
      const request = {
        documentId: docId,
        examName: examNameValue,
        totalQuestions: totalQ,
        singleChoiceCount: single,
        multipleChoiceCount: multiple,
        trueFalseCount: trueFalse,
        essayCount: essay,
      }

      const result = await examService.saveExam(request, allQuestions)
      // Calculate final generation time using captured start time
      const finalTime = Math.floor((Date.now() - generationStartTime) / 1000)
      setTotalGenerationTime(finalTime)
      setGeneratedExam(result)
      setMessage({ type: 'success', text: 'Tạo đề thi thành công!' })
    } catch (error) {
      setMessage({
        type: 'error',
        text: error.response?.data || 'Lỗi khi tạo đề thi',
      })
      setTotalGenerationTime(null)
    } finally {
      setGenerating(false)
      setStartTime(null)
      setElapsedTime(0)
    }
  }

  const formatTime = (seconds) => {
    const mins = Math.floor(seconds / 60)
    const secs = seconds % 60
    if (mins > 0) {
      return `${mins} phút ${secs} giây`
    }
    return `${secs} giây`
  }

  const handleDownloadPdf = async () => {
    if (!generatedExam || !generatedExam.id) {
      setMessage({ type: 'error', text: 'Không có đề thi để tải xuống' })
      return
    }

    setDownloading('pdf')
    setMessage({ type: '', text: '' })

    try {
      const blob = await examService.downloadExamPdf(generatedExam.id)
      
      // Create download link
      const url = window.URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = `${generatedExam.examName.replace(/[^a-zA-Z0-9]/g, '_')}.pdf`
      document.body.appendChild(link)
      link.click()
      document.body.removeChild(link)
      window.URL.revokeObjectURL(url)
      
      setMessage({ type: 'success', text: 'Tải xuống PDF thành công!' })
    } catch (error) {
      console.error('Error downloading exam PDF:', error)
      setMessage({
        type: 'error',
        text: error.response?.data?.message || 'Lỗi khi tải xuống đề thi PDF',
      })
    } finally {
      setDownloading(null)
    }
  }

  const handleDownloadDocx = async () => {
    if (!generatedExam || !generatedExam.id) {
      setMessage({ type: 'error', text: 'Không có đề thi để tải xuống' })
      return
    }

    setDownloading('docx')
    setMessage({ type: '', text: '' })

    try {
      const blob = await examService.downloadExamDocx(generatedExam.id)
      
      // Create download link
      const url = window.URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = `${generatedExam.examName.replace(/[^a-zA-Z0-9]/g, '_')}.docx`
      document.body.appendChild(link)
      link.click()
      document.body.removeChild(link)
      window.URL.revokeObjectURL(url)
      
      setMessage({ type: 'success', text: 'Tải xuống DOCX thành công!' })
    } catch (error) {
      console.error('Error downloading exam DOCX:', error)
      setMessage({
        type: 'error',
        text: error.response?.data?.message || 'Lỗi khi tải xuống đề thi DOCX',
      })
    } finally {
      setDownloading(null)
    }
  }

  const renderQuestion = (q, index) => (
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
  )

  const renderExamContent = () => {
    // If we have questions by type (progressive rendering), use those
    const hasProgressiveQuestions = Object.values(questionsByType).some(q => q.length > 0)
    
    if (hasProgressiveQuestions) {
      const allQuestions = [
        ...questionsByType.SINGLE_CHOICE,
        ...questionsByType.MULTIPLE_CHOICE,
        ...questionsByType.TRUE_FALSE,
        ...questionsByType.ESSAY
      ]
      
      let questionIndex = 0
      const typeLabels = {
        SINGLE_CHOICE: 'câu hỏi 1 đáp án',
        MULTIPLE_CHOICE: 'câu hỏi nhiều đáp án',
        TRUE_FALSE: 'câu hỏi đúng/sai',
        ESSAY: 'câu hỏi tự luận'
      }
      
      return (
        <div className="exam-content">
          <h3>Nội dung đề thi: {generatedExam?.examName || examName || 'Đang tạo...'}</h3>
          
          {/* Single Choice Questions */}
          {questionsByType.SINGLE_CHOICE.length > 0 && (
            <div className="question-type-section">
              {/*{completedTypes.has('SINGLE_CHOICE') && (*/}
              {/*  <div className="type-completion-message">*/}
              {/*    ✓ {questionsByType.SINGLE_CHOICE.length} {typeLabels.SINGLE_CHOICE} đã tạo xong*/}
              {/*  </div>*/}
              {/*)}*/}
              {questionsByType.SINGLE_CHOICE.map((q) => {
                const globalIndex = questionIndex++
                return renderQuestion(q, globalIndex)
              })}
            </div>
          )}
          
          {/* Multiple Choice Questions */}
          {questionsByType.MULTIPLE_CHOICE.length > 0 && (
            <div className="question-type-section">
              {/*{completedTypes.has('MULTIPLE_CHOICE') && (*/}
              {/*  <div className="type-completion-message">*/}
              {/*    ✓ {questionsByType.MULTIPLE_CHOICE.length} {typeLabels.MULTIPLE_CHOICE} đã tạo xong*/}
              {/*  </div>*/}
              {/*)}*/}
              {questionsByType.MULTIPLE_CHOICE.map((q) => {
                const globalIndex = questionIndex++
                return renderQuestion(q, globalIndex)
              })}
            </div>
          )}
          
          {/* True/False Questions */}
          {questionsByType.TRUE_FALSE.length > 0 && (
            <div className="question-type-section">
              {/*{completedTypes.has('TRUE_FALSE') && (*/}
              {/*  <div className="type-completion-message">*/}
              {/*    ✓ {questionsByType.TRUE_FALSE.length} {typeLabels.TRUE_FALSE} đã tạo xong*/}
              {/*  </div>*/}
              {/*)}*/}
              {questionsByType.TRUE_FALSE.map((q) => {
                const globalIndex = questionIndex++
                return renderQuestion(q, globalIndex)
              })}
            </div>
          )}
          
          {/* Essay Questions */}
          {questionsByType.ESSAY.length > 0 && (
            <div className="question-type-section">
              {/*{completedTypes.has('ESSAY') && (*/}
              {/*  <div className="type-completion-message">*/}
              {/*    ✓ {questionsByType.ESSAY.length} {typeLabels.ESSAY} đã tạo xong*/}
              {/*  </div>*/}
              {/*)}*/}
              {questionsByType.ESSAY.map((q) => {
                const globalIndex = questionIndex++
                return renderQuestion(q, globalIndex)
              })}
            </div>
          )}
        </div>
      )
    }
    
    // Fallback to original rendering if exam is complete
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
          {questions.map((q, index) => renderQuestion(q, index))}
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
              disabled={generating}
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
              disabled={generating}
              className="form-control"
            />
          </div>

          <div className="form-group">
            <label>Tổng Số Câu Hỏi *</label>
            <input
              type="text"
              inputMode="numeric"
              pattern="[0-9]*"
              value={totalQuestions}
              onChange={(e) => handleNumberChange(e.target.value, setTotalQuestions)}
              onBlur={(e) => {
                if (e.target.value === '') {
                  setTotalQuestions('10')
                }
              }}
              placeholder="10"
              disabled={generating}
              className="form-control"
            />
          </div>

          <div className="form-group">
            <label>Trắc Nghiệm Một Lựa Chọn</label>
            <input
              type="text"
              inputMode="numeric"
              pattern="[0-9]*"
              value={singleChoiceCount}
              onChange={(e) => handleNumberChange(e.target.value, setSingleChoiceCount)}
              onBlur={(e) => {
                if (e.target.value === '') {
                  setSingleChoiceCount('0')
                }
              }}
              placeholder="0"
              disabled={generating}
              className="form-control"
            />
          </div>

          <div className="form-group">
            <label>Trắc Nghiệm Nhiều Lựa Chọn</label>
            <input
              type="text"
              inputMode="numeric"
              pattern="[0-9]*"
              value={multipleChoiceCount}
              onChange={(e) => handleNumberChange(e.target.value, setMultipleChoiceCount)}
              onBlur={(e) => {
                if (e.target.value === '') {
                  setMultipleChoiceCount('0')
                }
              }}
              placeholder="0"
              disabled={generating}
              className="form-control"
            />
          </div>

          <div className="form-group">
            <label>Số Câu Đúng/Sai</label>
            <input
              type="text"
              inputMode="numeric"
              pattern="[0-9]*"
              value={trueFalseCount}
              onChange={(e) => handleNumberChange(e.target.value, setTrueFalseCount)}
              onBlur={(e) => {
                if (e.target.value === '') {
                  setTrueFalseCount('0')
                }
              }}
              placeholder="0"
              disabled={generating}
              className="form-control"
            />
          </div>

          <div className="form-group">
            <label>Số Câu Tự Luận</label>
            <input
              type="text"
              inputMode="numeric"
              pattern="[0-9]*"
              value={essayCount}
              onChange={(e) => handleNumberChange(e.target.value, setEssayCount)}
              onBlur={(e) => {
                if (e.target.value === '') {
                  setEssayCount('0')
                }
              }}
              placeholder="0"
              disabled={generating}
              className="form-control"
            />
          </div>
        </div>

        {message.text && (
          <div className={`message ${message.type}`}>{message.text}</div>
        )}

        {generating && (
          <div className="generating-status">
            <div className="timer-display">
              <span className="timer-icon">⏱️</span>
              <span className="timer-text">
                Đang tạo đề thi... {formatTime(elapsedTime)}
              </span>
            </div>
            <div className="loading-spinner"></div>
          </div>
        )}

        <button
          onClick={handleGenerate}
          disabled={generating}
          className="generate-button"
        >
          {generating ? 'Đang tạo đề thi...' : 'Tạo Đề Thi'}
        </button>
      </div>

      {(generatedExam || Object.values(questionsByType).some(q => q.length > 0)) && (
        <div className="result-section">
          <h2>Đề Thi Đã Tạo</h2>
          {totalGenerationTime !== null && (
            <div className="generation-time-info">
              <span className="time-icon">⏱️</span>
              <span className="time-label">Thời gian tạo đề thi:</span>
              <span className="time-value">{formatTime(totalGenerationTime)}</span>
            </div>
          )}
          {renderExamContent()}
          {(generatedExam?.id || Object.values(questionsByType).some(q => q.length > 0)) && (
            <div className="download-section">
              <div className="download-buttons">
                <button
                  onClick={handleDownloadPdf}
                  disabled={downloading !== null || !generatedExam?.id}
                  className="download-button"
                >
                  {downloading === 'pdf' ? (
                    <>
                      <span className="download-spinner"></span>
                      <span>Đang tải xuống PDF...</span>
                    </>
                  ) : (
                    <>
                      <span className="download-icon">📄</span>
                      <span>Tải Xuống PDF</span>
                    </>
                  )}
                </button>
                <button
                  onClick={handleDownloadDocx}
                  disabled={downloading !== null || !generatedExam?.id}
                  className="download-button"
                >
                  {downloading === 'docx' ? (
                    <>
                      <span className="download-spinner"></span>
                      <span>Đang tải xuống DOCX...</span>
                    </>
                  ) : (
                    <>
                      <span className="download-icon">📝</span>
                      <span>Tải Xuống DOCX</span>
                    </>
                  )}
                </button>
              </div>
              {!generatedExam?.id && Object.values(questionsByType).some(q => q.length > 0) && (
                <p style={{ 
                  textAlign: 'center', 
                  color: '#c45a5a', 
                  marginTop: '0.5rem',
                  fontSize: '0.9rem'
                }}>
                  Vui lòng đợi đề thi được lưu để tải xuống
                </p>
              )}
            </div>
          )}
        </div>
      )}
    </div>
  )
}

export default ExamGenerator

