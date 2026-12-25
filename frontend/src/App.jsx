import { useEffect, useState } from 'react'
import { clearToken, currentUserEmail, getToken, setUnauthorizedHandler } from './api'
import AuthPage from './pages/AuthPage'
import VehiclesPage from './pages/VehiclesPage'
import ChatPage from './pages/ChatPage'
import DocumentsPage from './pages/DocumentsPage'

const TABS = [
  { id: 'vehicles', label: 'Vehicles' },
  { id: 'chat', label: 'AI Assistant' },
  { id: 'documents', label: 'Knowledge base' },
]

export default function App() {
  const [loggedIn, setLoggedIn] = useState(Boolean(getToken()))
  const [tab, setTab] = useState('vehicles')
  // when the user clicks "Ask the assistant" on a vehicle, the chat opens on that vehicle's conversation
  const [chatVehicle, setChatVehicle] = useState(null)

  const logout = () => {
    clearToken()
    setLoggedIn(false)
  }

  useEffect(() => setUnauthorizedHandler(logout), [])

  if (!loggedIn) return <AuthPage onLoggedIn={() => setLoggedIn(true)} />

  const openChatFor = (vehicle) => {
    setChatVehicle(vehicle)
    setTab('chat')
  }

  return (
    <div className="min-h-screen">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-6xl items-center gap-6 px-6 py-3">
          <span className="text-lg font-bold text-indigo-700">Smart Fleet Garage</span>
          <nav className="flex gap-1">
            {TABS.map((t) => (
              <button
                key={t.id}
                onClick={() => setTab(t.id)}
                className={`rounded-lg px-3 py-1.5 text-sm font-medium ${
                  tab === t.id ? 'bg-indigo-50 text-indigo-700' : 'text-slate-600 hover:bg-slate-100'
                }`}
              >
                {t.label}
              </button>
            ))}
          </nav>
          <div className="ml-auto flex items-center gap-3 text-sm text-slate-500">
            <span>{currentUserEmail()}</span>
            <button onClick={logout} className="text-indigo-600 hover:underline">Log out</button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-6 py-6">
        {tab === 'vehicles' && <VehiclesPage onAskAssistant={openChatFor} />}
        {tab === 'chat' && <ChatPage vehicle={chatVehicle} onClearVehicle={() => setChatVehicle(null)} />}
        {tab === 'documents' && <DocumentsPage />}
      </main>
    </div>
  )
}
