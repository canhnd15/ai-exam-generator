import { useState, useEffect } from 'react'
import { documentService } from '../services/api'
import './DocumentUpload.css'

function DocumentUpload() {
  const [file, setFile] = useState(null)
  const [uploading, setUploading] = useState(false)
  const [message, setMessage] = useState({ type: '', text: '' })
  const [documents, setDocuments] = useState([])

  const handleFileChange = (e) => {
    const selectedFile = e.target.files[0]
    if (selectedFile) {
      const ext = selectedFile.name.split('.').pop().toLowerCase()
      if (['pdf', 'doc', 'docx'].includes(ext)) {
        setFile(selectedFile)
        setMessage({ type: '', text: '' })
      } else {
        setMessage({ type: 'error', text: 'Chỉ chấp nhận file PDF, DOC, hoặc DOCX' })
        setFile(null)
      }
    }
  }

  const handleUpload = async () => {
    if (!file) {
      setMessage({ type: 'error', text: 'Vui lòng chọn file để tải lên' })
      return
    }

    setUploading(true)
    setMessage({ type: '', text: '' })

    try {
      const result = await documentService.uploadDocument(file)
      setMessage({ type: 'success', text: `Tải lên thành công: ${result.originalFileName}` })
      setFile(null)
      document.getElementById('file-input').value = ''
      loadDocuments()
    } catch (error) {
      setMessage({
        type: 'error',
        text: error.response?.data?.message || 'Lỗi khi tải file lên',
      })
    } finally {
      setUploading(false)
    }
  }

  const loadDocuments = async () => {
    try {
      const docs = await documentService.getAllDocuments()
      setDocuments(docs)
    } catch (error) {
      console.error('Error loading documents:', error)
    }
  }

  useEffect(() => {
    loadDocuments()
  }, [])

  const formatFileSize = (bytes) => {
    if (bytes === 0) return '0 Bytes'
    const k = 1024
    const sizes = ['Bytes', 'KB', 'MB', 'GB']
    const i = Math.floor(Math.log(bytes) / Math.log(k))
    return Math.round(bytes / Math.pow(k, i) * 100) / 100 + ' ' + sizes[i]
  }

  const formatDate = (dateString) => {
    return new Date(dateString).toLocaleString('vi-VN')
  }

  return (
    <div className="document-upload">
      <div className="upload-section">
        <h2>Tải Tài Liệu Lên</h2>
        <div className="upload-box">
          <input
            id="file-input"
            type="file"
            accept=".pdf,.doc,.docx"
            onChange={handleFileChange}
            className="file-input"
          />
          {file && (
            <div className="file-info">
              <p>
                <strong>File đã chọn:</strong> {file.name} ({formatFileSize(file.size)})
              </p>
            </div>
          )}
          <button
            onClick={handleUpload}
            disabled={!file || uploading}
            className="upload-button"
          >
            {uploading ? 'Đang tải lên...' : 'Tải Lên'}
          </button>
        </div>
        {message.text && (
          <div className={`message ${message.type}`}>{message.text}</div>
        )}
      </div>

      <div className="documents-section">
        <h2>Danh Sách Tài Liệu</h2>
        <button onClick={loadDocuments} className="refresh-button">
          Làm Mới
        </button>
        {documents.length === 0 ? (
          <p className="no-documents">Chưa có tài liệu nào được tải lên</p>
        ) : (
          <div className="documents-list">
            {documents.map((doc) => (
              <div key={doc.id} className="document-card">
                <h3>{doc.originalFileName}</h3>
                <div className="document-info">
                  <p>
                    <strong>Loại:</strong> {doc.fileType}
                  </p>
                  <p>
                    <strong>Kích thước:</strong> {formatFileSize(doc.fileSize)}
                  </p>
                  <p>
                    <strong>Số chunk:</strong> {doc.chunkCount}
                  </p>
                  <p>
                    <strong>Ngày tải:</strong> {formatDate(doc.uploadedAt)}
                  </p>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  )
}

export default DocumentUpload

