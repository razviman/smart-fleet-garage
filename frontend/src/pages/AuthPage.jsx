import { useState } from 'react'
import { api, setToken } from '../api'
import { Button, ErrorBox, Field } from '../components/ui'

export default function AuthPage({ onLoggedIn }) {
  const [mode, setMode] = useState('login')
  const [form, setForm] = useState({ fullName: '', email: '', password: '' })
  const [error, setError] = useState(null)
  const [loading, setLoading] = useState(false)

  const update = (key) => (e) => setForm({ ...form, [key]: e.target.value })

  async function submit(e) {
    e.preventDefault()
    setError(null)
    setLoading(true)
    try {
      const body = mode === 'login'
        ? { email: form.email, password: form.password }
        : form
      // auth: false -> a 403 here means wrong credentials, not an expired session
      const { token } = await api(`/api/auth/${mode}`, { method: 'POST', body, auth: false })
      setToken(token)
      onLoggedIn()
    } catch (err) {
      setError(mode === 'login' && err.message.includes('403') ? 'Wrong email or password.' : err.message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center px-4">
      <form onSubmit={submit} className="w-full max-w-sm space-y-4 rounded-xl border border-slate-200 bg-white p-8 shadow-sm">
        <div>
          <h1 className="text-2xl font-bold text-indigo-700">Smart Fleet Garage</h1>
          <p className="text-sm text-slate-500">{mode === 'login' ? 'Log in to your fleet' : 'Create an account'}</p>
        </div>
        {mode === 'register' && <Field label="Full name" value={form.fullName} onChange={update('fullName')} required />}
        <Field label="Email" type="email" value={form.email} onChange={update('email')} required />
        <Field label="Password" type="password" value={form.password} onChange={update('password')} required />
        <ErrorBox error={error} />
        <Button type="submit" disabled={loading} className="w-full">
          {loading ? 'Please wait…' : mode === 'login' ? 'Log in' : 'Register'}
        </Button>
        <p className="text-center text-sm text-slate-500">
          {mode === 'login' ? 'No account yet?' : 'Already registered?'}{' '}
          <button type="button" className="text-indigo-600 hover:underline"
            onClick={() => { setMode(mode === 'login' ? 'register' : 'login'); setError(null) }}>
            {mode === 'login' ? 'Register' : 'Log in'}
          </button>
        </p>
      </form>
    </div>
  )
}
