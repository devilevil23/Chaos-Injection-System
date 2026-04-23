import { useState } from 'react'
import { login } from '../api/chaosApi'
import { Lock } from 'lucide-react'

export default function LoginModal({ onLogin }) {
  const [username, setUsername] = useState('admin')
  const [password, setPassword] = useState('admin')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  const submit = async (e) => {
    e.preventDefault()
    setLoading(true)
    setError('')
    try {
      const res = await login(username, password)
      localStorage.setItem('token', res.data.token)
      onLogin(res.data)
    } catch {
      setError('Invalid credentials. Try admin/admin or user/user')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="fixed inset-0 bg-black/80 flex items-center justify-center z-50">
      <div className="bg-chaos-card border border-chaos-border rounded-2xl p-8 w-full max-w-sm space-y-6">
        <div className="text-center">
          <div className="w-12 h-12 bg-red-500/20 rounded-full flex items-center justify-center mx-auto mb-3">
            <Lock size={20} className="text-red-400" />
          </div>
          <h1 className="text-xl font-bold text-white">Chaos Dashboard</h1>
          <p className="text-slate-400 text-sm mt-1">Sign in to control the chaos</p>
        </div>

        <form onSubmit={submit} className="space-y-4">
          <div>
            <label className="text-xs text-slate-400 mb-1 block">Username</label>
            <input value={username} onChange={e => setUsername(e.target.value)}
              className="w-full bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-white text-sm"
              placeholder="admin" />
          </div>
          <div>
            <label className="text-xs text-slate-400 mb-1 block">Password</label>
            <input type="password" value={password} onChange={e => setPassword(e.target.value)}
              className="w-full bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-white text-sm"
              placeholder="admin" />
          </div>
          {error && <p className="text-red-400 text-xs">{error}</p>}
          <button type="submit" disabled={loading}
            className="w-full py-2.5 bg-red-600 hover:bg-red-700 disabled:opacity-50 text-white rounded-lg font-medium text-sm transition">
            {loading ? 'Signing in...' : 'Sign In'}
          </button>
        </form>

        <p className="text-center text-xs text-slate-500">
          Demo: <span className="text-slate-400">admin/admin</span> or <span className="text-slate-400">user/user</span>
        </p>
      </div>
    </div>
  )
}
