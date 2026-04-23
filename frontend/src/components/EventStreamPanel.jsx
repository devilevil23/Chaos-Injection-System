import { useEffect, useState, useCallback } from 'react'
import { Activity, Database, Zap, Play, Square, RefreshCw } from 'lucide-react'
import { LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, Legend, ResponsiveContainer } from 'recharts'
import { getCdcStats, getBacklogStatus, startBacklog, stopBacklog } from '../api/chaosApi'

const OPS = [
  { key: 'c', label: 'Create', color: 'text-green-400' },
  { key: 'u', label: 'Update', color: 'text-blue-400' },
  { key: 'd', label: 'Delete', color: 'text-red-400' },
  { key: 'r', label: 'Read/Snapshot', color: 'text-slate-400' },
]

function CdcTable({ title, ops }) {
  const total = Object.values(ops || {}).reduce((a, b) => a + (b || 0), 0)
  return (
    <div className="bg-chaos-card border border-chaos-border rounded-xl p-5">
      <div className="flex items-center justify-between mb-3">
        <h3 className="text-sm font-semibold text-slate-300 flex items-center gap-2">
          <Database size={14} /> {title}
        </h3>
        <span className="text-xs text-slate-500">total: {total}</span>
      </div>
      <div className="grid grid-cols-4 gap-2">
        {OPS.map(({ key, label, color }) => (
          <div key={key} className="border border-chaos-border rounded-lg p-2 bg-slate-800/50">
            <div className={`text-xs ${color}`}>{label}</div>
            <div className="text-lg font-bold text-white">{ops?.[key] ?? 0}</div>
          </div>
        ))}
      </div>
    </div>
  )
}

export default function EventStreamPanel() {
  const [cdc, setCdc] = useState({ users: {}, orders: {} })
  const [backlog, setBacklog] = useState({ status: 'IDLE' })
  const [series, setSeries] = useState([])
  const [form, setForm] = useState({ total: 1000, ratePerSecond: 100 })
  const [msg, setMsg] = useState('')

  const tick = useCallback(async () => {
    try {
      const [cdcRes, bkRes] = await Promise.all([getCdcStats(), getBacklogStatus()])
      setCdc(cdcRes.data || { users: {}, orders: {} })
      setBacklog(bkRes.data || { status: 'IDLE' })

      const u = cdcRes.data?.users || {}
      const o = cdcRes.data?.orders || {}
      const userTotal = (u.c || 0) + (u.u || 0) + (u.d || 0) + (u.r || 0)
      const orderTotal = (o.c || 0) + (o.u || 0) + (o.d || 0) + (o.r || 0)
      setSeries(prev => {
        const next = [...prev.slice(-29), {
          time: new Date().toLocaleTimeString(),
          users: userTotal,
          orders: orderTotal,
          backlog: bkRes.data?.published || 0,
        }]
        return next
      })
    } catch { /* chaos-service down */ }
  }, [])

  useEffect(() => { tick(); const i = setInterval(tick, 3000); return () => clearInterval(i) }, [tick])

  const onStart = async () => {
    setMsg('')
    try {
      const r = await startBacklog(Number(form.total), Number(form.ratePerSecond))
      setMsg(`✓ ${r.data?.status || 'started'}`)
      tick()
    } catch (e) { setMsg('✗ ' + (e.response?.data?.reason || e.message)) }
  }
  const onStop = async () => {
    try { await stopBacklog(); setMsg('✓ stop requested'); tick() }
    catch (e) { setMsg('✗ ' + e.message) }
  }

  const progressPct = backlog.total ? Math.round(100 * (backlog.published || 0) / backlog.total) : 0

  return (
    <div className="space-y-6">
      <div className="grid grid-cols-2 gap-4">
        <CdcTable title="CDC — public.users" ops={cdc.users} />
        <CdcTable title="CDC — public.orders" ops={cdc.orders} />
      </div>

      <div className="bg-chaos-card border border-chaos-border rounded-xl p-5">
        <div className="flex items-center justify-between mb-4">
          <h3 className="text-sm font-semibold text-slate-300 flex items-center gap-2">
            <Activity size={14} /> Event Throughput (cumulative)
          </h3>
          <button onClick={tick} className="text-slate-400 hover:text-white"><RefreshCw size={14} /></button>
        </div>
        <ResponsiveContainer width="100%" height={220}>
          <LineChart data={series}>
            <CartesianGrid strokeDasharray="3 3" stroke="#334155" />
            <XAxis dataKey="time" tick={{ fill: '#94a3b8', fontSize: 11 }} />
            <YAxis tick={{ fill: '#94a3b8', fontSize: 11 }} />
            <Tooltip contentStyle={{ background: '#1e293b', border: '1px solid #334155', borderRadius: 8 }} labelStyle={{ color: '#e2e8f0' }} />
            <Legend wrapperStyle={{ fontSize: 12 }} />
            <Line type="monotone" dataKey="users" stroke="#3b82f6" dot={false} strokeWidth={2} name="CDC users" />
            <Line type="monotone" dataKey="orders" stroke="#f97316" dot={false} strokeWidth={2} name="CDC orders" />
            <Line type="monotone" dataKey="backlog" stroke="#ef4444" dot={false} strokeWidth={2} name="Backlog published" />
          </LineChart>
        </ResponsiveContainer>
      </div>

      <div className="bg-chaos-card border border-chaos-border rounded-xl p-5">
        <div className="flex items-center justify-between mb-4">
          <h3 className="text-sm font-semibold text-slate-300 flex items-center gap-2">
            <Zap size={14} /> Kafka Backlog Simulator
          </h3>
          <span className={`text-xs px-2 py-0.5 rounded ${
            backlog.status === 'RUNNING' ? 'bg-yellow-500/20 text-yellow-400' :
            backlog.status === 'COMPLETE' ? 'bg-green-500/20 text-green-400' :
            backlog.status === 'STOPPING' ? 'bg-orange-500/20 text-orange-400' :
            'bg-slate-700 text-slate-300'
          }`}>{backlog.status}</span>
        </div>

        <div className="grid grid-cols-4 gap-3 mb-4">
          <input type="number" value={form.total} onChange={e => setForm(p => ({ ...p, total: e.target.value }))}
            placeholder="total" className="bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-sm text-white" />
          <input type="number" value={form.ratePerSecond} onChange={e => setForm(p => ({ ...p, ratePerSecond: e.target.value }))}
            placeholder="events / sec" className="bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-sm text-white" />
          <button onClick={onStart} disabled={backlog.status === 'RUNNING'}
            className="flex items-center justify-center gap-2 py-2 bg-red-600 hover:bg-red-700 disabled:bg-slate-700 text-white rounded-lg text-sm">
            <Play size={14} /> Start
          </button>
          <button onClick={onStop} disabled={backlog.status !== 'RUNNING'}
            className="flex items-center justify-center gap-2 py-2 bg-slate-700 hover:bg-slate-600 disabled:opacity-50 text-white rounded-lg text-sm">
            <Square size={14} /> Stop
          </button>
        </div>

        <div className="h-2 bg-slate-800 rounded-full overflow-hidden">
          <div className="h-full bg-red-500 transition-all" style={{ width: `${progressPct}%` }} />
        </div>
        <div className="flex justify-between text-xs text-slate-400 mt-2">
          <span>published: {backlog.published ?? 0} / {backlog.total ?? 0} · failed: {backlog.failed ?? 0}</span>
          <span>{progressPct}%</span>
        </div>
        {msg && <p className={`text-xs mt-2 ${msg.startsWith('✓') ? 'text-green-400' : 'text-red-400'}`}>{msg}</p>}
      </div>
    </div>
  )
}
