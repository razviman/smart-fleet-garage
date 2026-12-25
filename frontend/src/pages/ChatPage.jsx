import { useEffect, useRef, useState } from 'react'
import { api, currentUserEmail } from '../api'
import { Button, Card, ErrorBox, Select } from '../components/ui'

const ROLES = [
  { value: 'MECHANIC', label: 'Mechanic' },
  { value: 'FLEET_MANAGER', label: 'Fleet manager' },
  { value: 'DRIVER', label: 'Driver' },
]
const TONES = [
  { value: 'FRIENDLY', label: 'Friendly' },
  { value: 'FORMAL', label: 'Formal' },
  { value: 'CONCISE', label: 'Concise' },
]

// the RAG prompt asks the model to end with "[source: file.md]"; we pull those out and show them as chips
const SOURCE_RE = /\[source:\s*([^\]]+)\]/gi
function splitSources(text) {
  const sources = [...new Set([...text.matchAll(SOURCE_RE)].flatMap((m) => m[1].split(',').map((s) => s.trim())))]
  return { body: text.replace(SOURCE_RE, '').trim(), sources }
}

function describeVehicle(v) {
  return `${v.brand} ${v.model} (id ${v.id}), year ${v.year}, ${v.fuelType}, engine ${v.engineCode}, ${v.currentMileage} km, VIN ${v.vin}`
}

export default function ChatPage({ vehicle, onClearVehicle }) {
  // the same ids the backend uses for memory: one conversation per vehicle, plus one general per user
  const conversationId = vehicle ? `vehicle-${vehicle.id}` : `general-${currentUserEmail()}`.slice(0, 36)

  const [messages, setMessages] = useState([])
  const [input, setInput] = useState('')
  const [role, setRole] = useState('MECHANIC')
  const [tone, setTone] = useState('FRIENDLY')
  const [useDocs, setUseDocs] = useState(true)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [tools, setTools] = useState([])
  const bottom = useRef(null)

  // the tools the agent received from the fleet-service MCP server
  useEffect(() => {
    api('/api/ai/tools').then(setTools).catch(() => setTools([]))
  }, [])

  // load the stored conversation from MySQL, so the chat survives a page reload or a restart
  useEffect(() => {
    setError(null)
    api(`/api/ai/conversations/${encodeURIComponent(conversationId)}`)
      .then((history) => setMessages(history.map((m) => ({ type: m.type, text: m.text }))))
      .catch((err) => setError(err.message))
  }, [conversationId])

  useEffect(() => { bottom.current?.scrollIntoView({ behavior: 'smooth' }) }, [messages, loading])

  async function send(e) {
    e.preventDefault()
    const message = input.trim()
    if (!message || loading) return
    setInput('')
    setError(null)
    setMessages((m) => [...m, { type: 'USER', text: message }])
    setLoading(true)
    try {
      const params = new URLSearchParams({ message, role, tone, useDocs })
      // tell the assistant which car this conversation is about, so it does not guess one from the fleet documents
      if (vehicle) params.set('vehicleInfo', describeVehicle(vehicle))
      const answer = vehicle
        ? await api(`/api/ai/vehicles/${vehicle.id}/chat?${params}`)
        : await api(`/api/ai/chat?${params}`, { headers: { 'X-Conversation-Id': conversationId } })
      setMessages((m) => [...m, { type: 'ASSISTANT', text: answer.answer, toolCalls: answer.toolCalls }])
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }

  async function clear() {
    await api(`/api/ai/conversations/${encodeURIComponent(conversationId)}`, { method: 'DELETE' })
    setMessages([])
  }

  return (
    <div className="grid gap-6 lg:grid-cols-[260px_1fr]">
      <Card title="Settings" className="h-fit">
        <div className="space-y-4">
          <div className="text-sm">
            <span className="mb-1 block font-medium text-slate-600">Conversation</span>
            {vehicle ? (
              <div className="rounded-lg bg-indigo-50 px-3 py-2 text-indigo-800">
                {vehicle.brand} {vehicle.model}
                <button onClick={onClearVehicle} className="ml-2 text-xs text-indigo-600 hover:underline">switch to general</button>
              </div>
            ) : (
              <div className="rounded-lg bg-slate-100 px-3 py-2 text-slate-600">General chat</div>
            )}
          </div>
          <Select label="Assistant role" options={ROLES} value={role} onChange={(e) => setRole(e.target.value)} />
          <Select label="Tone" options={TONES} value={tone} onChange={(e) => setTone(e.target.value)} />
          <label className="flex items-start gap-2 text-sm">
            <input type="checkbox" checked={useDocs} onChange={(e) => setUseDocs(e.target.checked)} className="mt-1" />
            <span>
              <span className="font-medium text-slate-700">Use fleet documents (RAG)</span>
              <span className="block text-xs text-slate-500">Turn off to compare with the model's own knowledge.</span>
            </span>
          </label>
          <Button variant="danger" onClick={clear} className="w-full">Clear conversation memory</Button>
          <div className="text-sm">
            <span className="mb-1 block font-medium text-slate-600">Agent tools (from the MCP server)</span>
            {tools.length === 0 ? (
              <span className="text-xs text-slate-400">fleet-service MCP server not reachable</span>
            ) : (
              <ul className="space-y-1">
                {tools.map((t) => (
                  <li key={t.name} title={t.description} className="cursor-help rounded-md bg-amber-50 px-2 py-1 font-mono text-xs text-amber-800 ring-1 ring-amber-200">🔧 {t.name}</li>
                ))}
              </ul>
            )}
          </div>
        </div>
      </Card>

      <Card className="flex h-[75vh] flex-col">
        <div className="flex-1 space-y-4 overflow-y-auto pr-2">
          {messages.length === 0 && !loading && (
            <p className="mt-10 text-center text-sm text-slate-400">
              Ask something like “My brakes are squeaking, what should I do?”, “Who approves a 3000 RON repair?” or “Book a service for my car next Friday.”
            </p>
          )}
          {messages.map((m, i) => <Message key={i} message={m} />)}
          {loading && <div className="text-sm italic text-slate-400">The assistant is thinking… (a local model can take a while)</div>}
          <div ref={bottom} />
        </div>
        <ErrorBox error={error} />
        <form onSubmit={send} className="mt-4 flex gap-2">
          <input
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder="Type your question…"
            className="flex-1 rounded-lg border border-slate-300 px-3 py-2 outline-none focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100"
          />
          <Button type="submit" disabled={loading || !input.trim()}>Send</Button>
        </form>
      </Card>
    </div>
  )
}

function Message({ message }) {
  const isUser = message.type === 'USER'
  const { body, sources } = isUser ? { body: message.text, sources: [] } : splitSources(message.text)
  return (
    <div className={`flex ${isUser ? 'justify-end' : 'justify-start'}`}>
      <div className={`max-w-[80%] rounded-2xl px-4 py-2 text-sm whitespace-pre-wrap ${
        isUser ? 'bg-indigo-600 text-white' : 'bg-slate-100 text-slate-800'
      }`}>
        {message.toolCalls?.length > 0 && (
          <div className="mb-2 space-y-1">
            {message.toolCalls.map((call, i) => (
              <div key={i} className="rounded-md bg-amber-50 px-2 py-1 font-mono text-xs text-amber-800 ring-1 ring-amber-200">🔧 {call} <span className="text-amber-500">· via MCP</span></div>
            ))}
          </div>
        )}
        {body}
        {sources.length > 0 && (
          <div className="mt-2 flex flex-wrap gap-1">
            {sources.map((s) => (
              <span key={s} className="rounded-full bg-white px-2 py-0.5 text-xs text-indigo-700 ring-1 ring-indigo-200">📄 {s}</span>
            ))}
          </div>
        )}
      </div>
    </div>
  )
}
