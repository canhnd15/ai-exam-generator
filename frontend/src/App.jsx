import { useState } from 'react'
import DocumentUpload from './components/DocumentUpload'
import ExamGenerator from './components/ExamGenerator'
import './App.css'

function App() {
  const [activeTab, setActiveTab] = useState('upload')

  return (
    <div className="app">
      <header className="app-header">
        <h1>HỆ THỐNG TẠO ĐỀ THI VỚI AI</h1>
        <nav className="nav-tabs">
          <button
            className={activeTab === 'upload' ? 'active' : ''}
            onClick={() => setActiveTab('upload')}
          >
            Tải Tài Liệu
          </button>
          <button
            className={activeTab === 'generate' ? 'active' : ''}
            onClick={() => setActiveTab('generate')}
          >
            Tạo Đề Thi Với AI
          </button>
        </nav>
      </header>
      
      <main className="app-main">
        {activeTab === 'upload' && <DocumentUpload />}
        {activeTab === 'generate' && <ExamGenerator />}
      </main>
    </div>
  )
}

export default App

