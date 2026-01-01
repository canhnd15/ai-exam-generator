import { useState } from 'react'
import DocumentUpload from './components/DocumentUpload'
import ExamGenerator from './components/ExamGenerator'
import ExamList from './components/ExamList'
import './App.css'

function App() {
  const [activeTab, setActiveTab] = useState('upload')

  return (
    <div className="app">
      <header className="app-header">
        <h1>Hệ Thống Tạo Đề Thi Quân Sự</h1>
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
            Tạo Đề Thi
          </button>
          <button
            className={activeTab === 'list' ? 'active' : ''}
            onClick={() => setActiveTab('list')}
          >
            Danh Sách Đề Thi
          </button>
        </nav>
      </header>
      
      <main className="app-main">
        {activeTab === 'upload' && <DocumentUpload />}
        {activeTab === 'generate' && <ExamGenerator />}
        {activeTab === 'list' && <ExamList />}
      </main>
    </div>
  )
}

export default App

