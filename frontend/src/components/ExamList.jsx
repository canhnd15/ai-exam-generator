import { useState, useEffect } from 'react'
import { examService } from '../services/api'
import './ExamList.css'

function ExamList() {
  const [exams, setExams] = useState([])
  const [loading, setLoading] = useState(true)
  const [message, setMessage] = useState({ type: '', text: '' })

  useEffect(() => {
    loadExams()
  }, [])

  const loadExams = async () => {
    try {
      setLoading(true)
      const examList = await examService.getAllExams()
      setExams(examList)
      setMessage({ type: '', text: '' })
    } catch (error) {
      console.error('Error loading exams:', error)
      setMessage({ type: 'error', text: 'Lỗi khi tải danh sách đề thi' })
    } finally {
      setLoading(false)
    }
  }

  const handleDownloadPdf = async (examId, examName) => {
    try {
      const response = await fetch(`http://localhost:8080/api/exams/${examId}/download`, {
        method: 'GET',
      })
      
      if (!response.ok) {
        throw new Error('Failed to download PDF')
      }
      
      const blob = await response.blob()
      const url = window.URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = `${examName.replace(/[^a-zA-Z0-9]/g, '_')}.pdf`
      document.body.appendChild(a)
      a.click()
      window.URL.revokeObjectURL(url)
      document.body.removeChild(a)
    } catch (error) {
      console.error('Error downloading PDF:', error)
      setMessage({ type: 'error', text: 'Lỗi khi tải PDF' })
    }
  }

  const formatDate = (dateString) => {
    return new Date(dateString).toLocaleString('vi-VN')
  }

  if (loading) {
    return <div className="exam-list-loading">Đang tải danh sách đề thi...</div>
  }

  return (
    <div className="exam-list">
      <div className="exam-list-header">
        <h2>Danh Sách Đề Thi</h2>
        <button onClick={loadExams} className="refresh-button">
          Làm Mới
        </button>
      </div>

      {message.text && (
        <div className={`message ${message.type}`}>{message.text}</div>
      )}

      {exams.length === 0 ? (
        <p className="no-exams">Chưa có đề thi nào được tạo</p>
      ) : (
        <div className="exams-grid">
          {exams.map((exam) => (
            <div key={exam.id} className="exam-card">
              <div className="exam-card-header">
                <h3>{exam.examName}</h3>
                <span className="exam-date">{formatDate(exam.createdAt)}</span>
              </div>
              <div className="exam-card-info">
                <p><strong>Tài liệu:</strong> {exam.document?.originalFileName || 'N/A'}</p>
                <p><strong>Tổng số câu:</strong> {exam.totalQuestions}</p>
                <div className="exam-stats">
                  <span>Trắc nghiệm 1: {exam.singleChoiceCount}</span>
                  <span>Trắc nghiệm nhiều: {exam.multipleChoiceCount}</span>
                  <span>Đúng/Sai: {exam.trueFalseCount}</span>
                  <span>Tự luận: {exam.essayCount}</span>
                </div>
              </div>
              <div className="exam-card-actions">
                <button
                  onClick={() => handleDownloadPdf(exam.id, exam.examName)}
                  className="download-button"
                >
                  Tải PDF
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}

export default ExamList

