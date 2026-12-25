import { useState } from 'react'
import { api } from '../api'
import { Button, Card, ErrorBox, Field } from '../components/ui'

// Shows the "retrieval" half of RAG on its own: what Qdrant finds for a query, and how similar it is.
export default function DocumentsPage() {
  const [ingestResult, setIngestResult] = useState(null)
  const [ingesting, setIngesting] = useState(false)
  const [query, setQuery] = useState('my brakes are squeaking')
  const [topK, setTopK] = useState(4)
  const [threshold, setThreshold] = useState(0)
  const [results, setResults] = useState(null)
  const [searching, setSearching] = useState(false)
  const [error, setError] = useState(null)

  async function ingest() {
    setError(null)
    setIngesting(true)
    try {
      setIngestResult(await api('/api/ai/documents/ingest', { method: 'POST' }))
    } catch (err) {
      setError(err.message)
    } finally {
      setIngesting(false)
    }
  }

  async function search(e) {
    e.preventDefault()
    setError(null)
    setSearching(true)
    try {
      const params = new URLSearchParams({ query, topK, threshold })
      setResults(await api(`/api/ai/documents/search?${params}`))
    } catch (err) {
      setError(err.message)
    } finally {
      setSearching(false)
    }
  }

  return (
    <div className="space-y-6">
      <ErrorBox error={error} />
      <Card
        title="1. Load the fleet documents into Qdrant"
        actions={<Button onClick={ingest} disabled={ingesting}>{ingesting ? 'Embedding…' : 'Ingest documents'}</Button>}
      >
        <p className="text-sm text-slate-600">
          Reads the Markdown files in <code>ai-service/src/main/resources/docs</code>, splits them into chunks,
          turns each chunk into a vector with <code>mxbai-embed-large</code> and stores it in Qdrant.
          Running it again replaces the old chunks.
        </p>
        {ingestResult && (
          <ul className="mt-3 grid gap-2 sm:grid-cols-2">
            {Object.entries(ingestResult).map(([file, chunks]) => (
              <li key={file} className="rounded-lg bg-slate-50 px-3 py-2 text-sm">
                <span className="font-medium">{file}</span> <span className="text-slate-500">→ {chunks} chunks</span>
              </li>
            ))}
          </ul>
        )}
      </Card>

      <Card title="2. Semantic search (no LLM involved)">
        <form onSubmit={search} className="grid gap-3 sm:grid-cols-[1fr_100px_120px_auto] sm:items-end">
          <Field label="Query" value={query} onChange={(e) => setQuery(e.target.value)} required />
          <Field label="Top K" type="number" min={1} max={10} value={topK} onChange={(e) => setTopK(e.target.value)} />
          <Field label="Min. score" type="number" min={0} max={1} step={0.05} value={threshold} onChange={(e) => setThreshold(e.target.value)} />
          <Button type="submit" disabled={searching}>{searching ? 'Searching…' : 'Search'}</Button>
        </form>
        <p className="mt-2 text-xs text-slate-500">
          The chat uses Top K = 4 and min. score = 0.5. Try an unrelated query (“best pizza in Bucharest”) to see low scores.
        </p>

        {results && (
          <ol className="mt-4 space-y-3">
            {results.length === 0 && <p className="text-sm text-slate-500">Nothing above the minimum score.</p>}
            {results.map((r, i) => (
              <li key={i} className="rounded-lg border border-slate-200 p-3">
                <div className="mb-2 flex items-center gap-3">
                  <div className="h-2 w-32 overflow-hidden rounded-full bg-slate-100">
                    <div
                      className={`h-full ${r.score >= 0.5 ? 'bg-indigo-500' : 'bg-slate-400'}`}
                      style={{ width: `${Math.round((r.score ?? 0) * 100)}%` }}
                    />
                  </div>
                  <span className="text-sm font-semibold">{r.score}</span>
                  <span className="text-xs text-slate-500">📄 {r.source}</span>
                </div>
                <p className="whitespace-pre-wrap text-sm text-slate-700">{r.text}</p>
              </li>
            ))}
          </ol>
        )}
      </Card>
    </div>
  )
}
