import { useState } from 'react'
import { injectChaos, resetAllChaos } from '../api/chaosApi'
import { Zap, RotateCcw } from 'lucide-react'

export default function ChaosInjector({ onApplied }) {
  const [service, setService] = useState('all')
  const [type, setType] = useState('latency')
  const [enabled, setEnabled] = useState(true)
  const [latencyMs, setLatencyMs] = useState(2000)
  const [failureRate, setFailureRate] = useState(70)
  const [loading, setLoading] = useState(false)
  const [result, setResult] = useState(null)

  const apply = async () => {
    setLoading(true)
    try {
      const res = await injectChaos({ service, type, enabled, latencyMs: Number(latencyMs), failureRate: Number(failureRate) })
      setResult({ ok: true, data: res.data })
      onApplied?.()
    } catch (e) {
      setResult({ ok: false, error: e.message })
    } finally {
      setLoading(false)
    }
  }

  const reset = async () => {
    setLoading(true)
    try {
      await resetAllChaos()
      setResult({ ok: true, data: [{ message: 'All chaos reset' }] })
      onApplied?.()
    } catch (e) {
      setResult({ ok: false, error: e.message })
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="bg-chaos-card border border-chaos-border rounded-xl p-6 space-y-5">
      <h2 className="text-lg font-semibold text-white flex items-center gap-2">
        <Zap size={18} className="text-yellow-400" /> Chaos Injector
      </h2>

      <div className="grid grid-cols-2 gap-4">
        <div>
          <label className="text-xs text-slate-400 mb-1 block">Target Service</label>
          <select value={service} onChange={e => setService(e.target.value)}
            className="w-full bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-sm text-white">
            <option value="all">All Services</option>
            <option value="user-service">User Service</option>
            <option value="order-service">Order Service</option>
          </select>
        </div>
        <div>
          <label className="text-xs text-slate-400 mb-1 block">Chaos Type</label>
          <select value={type} onChange={e => setType(e.target.value)}
            className="w-full bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-sm text-white">
            <option value="latency">Latency Injection</option>
            <option value="failure">Random Failures</option>
            <option value="service-down">Service Down</option>
            <option value="reset">Reset</option>
          </select>
        </div>
      </div>

      {type === 'latency' && (
        <div>
          <label className="text-xs text-slate-400 mb-1 block">Latency (ms): {latencyMs}</label>
          <input type="range" min="100" max="10000" step="100" value={latencyMs}
            onChange={e => setLatencyMs(e.target.value)}
            className="w-full accent-yellow-400" />
          <div className="flex justify-between text-xs text-slate-500 mt-1">
            <span>100ms</span><span>10s</span>
          </div>
        </div>
      )}

      {type === 'failure' && (
        <div>
          <label className="text-xs text-slate-400 mb-1 block">Failure Rate: {failureRate}%</label>
          <input type="range" min="0" max="100" step="5" value={failureRate}
            onChange={e => setFailureRate(e.target.value)}
            className="w-full accent-red-400" />
          <div className="flex justify-between text-xs text-slate-500 mt-1">
            <span>0%</span><span>100%</span>
          </div>
        </div>
      )}

      {type !== 'reset' && (
        <div className="flex items-center gap-3">
          <label className="text-sm text-slate-300">Enable</label>
          <button onClick={() => setEnabled(!enabled)}
            className={`relative w-12 h-6 rounded-full transition-colors ${enabled ? 'bg-red-500' : 'bg-slate-600'}`}>
            <span className={`absolute top-1 w-4 h-4 bg-white rounded-full transition-transform ${enabled ? 'translate-x-7' : 'translate-x-1'}`} />
          </button>
          <span className={`text-xs font-bold ${enabled ? 'text-red-400' : 'text-green-400'}`}>
            {enabled ? 'WILL ENABLE' : 'WILL DISABLE'}
          </span>
        </div>
      )}

      <div className="flex gap-3">
        <button onClick={apply} disabled={loading}
          className="flex-1 py-2.5 bg-red-600 hover:bg-red-700 disabled:opacity-50 text-white rounded-lg font-medium text-sm transition flex items-center justify-center gap-2">
          <Zap size={14} /> {loading ? 'Applying...' : 'Apply Chaos'}
        </button>
        <button onClick={reset} disabled={loading}
          className="px-4 py-2.5 bg-slate-700 hover:bg-slate-600 text-white rounded-lg text-sm transition flex items-center gap-2">
          <RotateCcw size={14} /> Reset All
        </button>
      </div>

      {result && (
        <div className={`rounded-lg p-3 text-xs font-mono ${result.ok ? 'bg-green-500/10 text-green-400 border border-green-500/30' : 'bg-red-500/10 text-red-400 border border-red-500/30'}`}>
          {result.ok ? JSON.stringify(result.data, null, 2) : result.error}
        </div>
      )}
    </div>
  )
}
