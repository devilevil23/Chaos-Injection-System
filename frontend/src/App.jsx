import { useState, useEffect, useCallback } from 'react'
import { getChaosStatus, getAuditLog, injectChaos, getUsers, getOrders, createUser, createOrder } from './api/chaosApi'
import ServiceCard from './components/ServiceCard'
import ChaosInjector from './components/ChaosInjector'
import MetricsChart from './components/MetricsChart'
import AuditLog from './components/AuditLog'
import LoginModal from './components/LoginModal'
import EventStreamPanel from './components/EventStreamPanel'
import { Activity, Users, ShoppingCart, Zap, RefreshCw, LogOut, ExternalLink } from 'lucide-react'

const TABS = ['Dashboard', 'Users', 'Orders', 'Chaos Lab', 'Event Stream']

export default function App() {
  const [token, setToken] = useState(localStorage.getItem('token'))
  const [tab, setTab] = useState('Dashboard')
  const [chaosStatus, setChaosStatus] = useState([])
  const [auditLog, setAuditLog] = useState([])
  const [users, setUsers] = useState([])
  const [orders, setOrders] = useState([])
  const [metrics, setMetrics] = useState([])
  const [loading, setLoading] = useState(false)

  // New user/order forms
  const [newUser, setNewUser] = useState({ name: '', email: '' })
  const [newOrder, setNewOrder] = useState({ userId: '', product: '', quantity: 1, price: '' })
  const [formMsg, setFormMsg] = useState('')

  const fetchStatus = useCallback(async () => {
    try {
      const res = await getChaosStatus()
      setChaosStatus(res.data)
    } catch { /* chaos-service may be down */ }
    try {
      const res = await getAuditLog()
      setAuditLog(res.data)
    } catch {}
  }, [])

  const fetchData = useCallback(async () => {
    try { const r = await getUsers(); setUsers(r.data) } catch {}
    try { const r = await getOrders(); setOrders(r.data) } catch {}
  }, [])

  // Collect latency metrics over time
  useEffect(() => {
    const interval = setInterval(async () => {
      const now = new Date().toLocaleTimeString()
      const point = { time: now }
      try {
        const t0 = Date.now()
        await getUsers()
        point.userService = Date.now() - t0
      } catch { point.userService = null }
      try {
        const t0 = Date.now()
        await getOrders()
        point.orderService = Date.now() - t0
      } catch { point.orderService = null }
      setMetrics(prev => [...prev.slice(-20), point])
    }, 5000)
    return () => clearInterval(interval)
  }, [])

  useEffect(() => {
    if (!token) return
    fetchStatus()
    fetchData()
    const interval = setInterval(fetchStatus, 5000)
    return () => clearInterval(interval)
  }, [token, fetchStatus, fetchData])

  const handleInject = async (service, type, enabled) => {
    const defaults = { latencyMs: 2000, failureRate: 70 }
    await injectChaos({ service, type, enabled, ...defaults })
    fetchStatus()
  }

  const getChaosForService = (name) => {
    const entry = chaosStatus.find(s => s.service === name)
    return entry?.chaos || null
  }

  const submitUser = async (e) => {
    e.preventDefault()
    setFormMsg('')
    try {
      await createUser(newUser)
      setFormMsg('✓ User created')
      setNewUser({ name: '', email: '' })
      fetchData()
    } catch (err) {
      setFormMsg('✗ ' + (err.response?.data?.error || err.message))
    }
  }

  const submitOrder = async (e) => {
    e.preventDefault()
    setFormMsg('')
    try {
      await createOrder({ ...newOrder, userId: Number(newOrder.userId), quantity: Number(newOrder.quantity), price: Number(newOrder.price) })
      setFormMsg('✓ Order created')
      setNewOrder({ userId: '', product: '', quantity: 1, price: '' })
      fetchData()
    } catch (err) {
      setFormMsg('✗ ' + (err.response?.data?.message || err.message))
    }
  }

  if (!token) return <LoginModal onLogin={d => { setToken(d.token) }} />

  return (
    <div className="min-h-screen bg-chaos-dark">
      {/* Header */}
      <header className="border-b border-chaos-border bg-chaos-card/50 backdrop-blur sticky top-0 z-40">
        <div className="max-w-7xl mx-auto px-6 py-3 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="w-8 h-8 bg-red-500/20 rounded-lg flex items-center justify-center">
              <Zap size={16} className="text-red-400" />
            </div>
            <div>
              <h1 className="font-bold text-white text-sm">Chaos Engineering</h1>
              <p className="text-xs text-slate-500">Failure Injection System</p>
            </div>
          </div>

          <nav className="flex gap-1">
            {TABS.map(t => (
              <button key={t} onClick={() => setTab(t)}
                className={`px-4 py-1.5 rounded-lg text-sm transition ${
                  tab === t ? 'bg-red-600 text-white' : 'text-slate-400 hover:text-white hover:bg-slate-700'
                }`}>
                {t}
              </button>
            ))}
          </nav>

          <div className="flex items-center gap-3">
            <a href="http://localhost:3001" target="_blank" rel="noreferrer"
              className="text-xs text-slate-400 hover:text-white flex items-center gap-1">
              <ExternalLink size={12} /> Grafana
            </a>
            <button onClick={() => { localStorage.removeItem('token'); setToken(null) }}
              className="text-slate-400 hover:text-white">
              <LogOut size={16} />
            </button>
          </div>
        </div>
      </header>

      <main className="max-w-7xl mx-auto px-6 py-8">

        {/* DASHBOARD TAB */}
        {tab === 'Dashboard' && (
          <div className="space-y-6">
            {/* Stats row */}
            <div className="grid grid-cols-4 gap-4">
              {[
                { label: 'Total Users', value: users.length, icon: Users, color: 'blue' },
                { label: 'Total Orders', value: orders.length, icon: ShoppingCart, color: 'orange' },
                { label: 'Services Under Chaos', value: chaosStatus.filter(s => s.chaos?.failureEnabled || s.chaos?.latencyEnabled || s.chaos?.serviceDown).length, icon: Zap, color: 'red' },
                { label: 'Chaos Commands', value: auditLog.length, icon: Activity, color: 'purple' },
              ].map(({ label, value, icon: Icon, color }) => (
                <div key={label} className="bg-chaos-card border border-chaos-border rounded-xl p-4">
                  <div className="flex items-center justify-between mb-2">
                    <span className="text-xs text-slate-400">{label}</span>
                    <Icon size={14} className={`text-${color}-400`} />
                  </div>
                  <div className="text-2xl font-bold text-white">{value}</div>
                </div>
              ))}
            </div>

            {/* Service cards */}
            <div>
              <div className="flex items-center justify-between mb-3">
                <h2 className="text-sm font-semibold text-slate-300">Service Chaos State</h2>
                <button onClick={fetchStatus} className="text-slate-400 hover:text-white">
                  <RefreshCw size={14} />
                </button>
              </div>
              <div className="grid grid-cols-2 gap-4">
                <ServiceCard name="user-service" chaos={getChaosForService('user-service')} onInject={handleInject} />
                <ServiceCard name="order-service" chaos={getChaosForService('order-service')} onInject={handleInject} />
              </div>
            </div>

            {/* Metrics chart */}
            <MetricsChart data={metrics} title="Response Time (ms) — Live" />

            {/* Audit log */}
            <AuditLog logs={auditLog} />
          </div>
        )}

        {/* USERS TAB */}
        {tab === 'Users' && (
          <div className="space-y-6">
            <div className="bg-chaos-card border border-chaos-border rounded-xl p-6">
              <h2 className="font-semibold text-white mb-4">Create User</h2>
              <form onSubmit={submitUser} className="flex gap-3">
                <input value={newUser.name} onChange={e => setNewUser(p => ({ ...p, name: e.target.value }))}
                  placeholder="Name" required
                  className="flex-1 bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-sm text-white" />
                <input value={newUser.email} onChange={e => setNewUser(p => ({ ...p, email: e.target.value }))}
                  placeholder="Email" type="email" required
                  className="flex-1 bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-sm text-white" />
                <button type="submit" className="px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white rounded-lg text-sm">
                  Create
                </button>
              </form>
              {formMsg && <p className={`text-xs mt-2 ${formMsg.startsWith('✓') ? 'text-green-400' : 'text-red-400'}`}>{formMsg}</p>}
            </div>

            <div className="bg-chaos-card border border-chaos-border rounded-xl overflow-hidden">
              <table className="w-full text-sm">
                <thead className="bg-slate-800/50">
                  <tr>
                    {['ID', 'Name', 'Email', 'Active', 'Created'].map(h => (
                      <th key={h} className="text-left px-4 py-3 text-xs text-slate-400 font-medium">{h}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {users.map(u => (
                    <tr key={u.id} className="border-t border-chaos-border hover:bg-slate-800/30">
                      <td className="px-4 py-3 text-slate-400">{u.id}</td>
                      <td className="px-4 py-3 text-white">{u.name}</td>
                      <td className="px-4 py-3 text-slate-300">{u.email}</td>
                      <td className="px-4 py-3">
                        <span className={`text-xs px-2 py-0.5 rounded ${u.active ? 'bg-green-500/20 text-green-400' : 'bg-red-500/20 text-red-400'}`}>
                          {u.active ? 'Active' : 'Inactive'}
                        </span>
                      </td>
                      <td className="px-4 py-3 text-slate-400 text-xs">{new Date(u.createdAt).toLocaleDateString()}</td>
                    </tr>
                  ))}
                  {!users.length && (
                    <tr><td colSpan={5} className="px-4 py-8 text-center text-slate-500">No users yet</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* ORDERS TAB */}
        {tab === 'Orders' && (
          <div className="space-y-6">
            <div className="bg-chaos-card border border-chaos-border rounded-xl p-6">
              <h2 className="font-semibold text-white mb-4">Create Order</h2>
              <form onSubmit={submitOrder} className="grid grid-cols-4 gap-3">
                <input value={newOrder.userId} onChange={e => setNewOrder(p => ({ ...p, userId: e.target.value }))}
                  placeholder="User ID" type="number" required
                  className="bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-sm text-white" />
                <input value={newOrder.product} onChange={e => setNewOrder(p => ({ ...p, product: e.target.value }))}
                  placeholder="Product" required
                  className="bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-sm text-white" />
                <input value={newOrder.quantity} onChange={e => setNewOrder(p => ({ ...p, quantity: e.target.value }))}
                  placeholder="Qty" type="number" min="1" required
                  className="bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-sm text-white" />
                <input value={newOrder.price} onChange={e => setNewOrder(p => ({ ...p, price: e.target.value }))}
                  placeholder="Price" type="number" step="0.01" required
                  className="bg-slate-800 border border-chaos-border rounded-lg px-3 py-2 text-sm text-white" />
                <button type="submit" className="col-span-4 py-2 bg-orange-600 hover:bg-orange-700 text-white rounded-lg text-sm">
                  Create Order (calls user-service via Feign)
                </button>
              </form>
              {formMsg && <p className={`text-xs mt-2 ${formMsg.startsWith('✓') ? 'text-green-400' : 'text-red-400'}`}>{formMsg}</p>}
            </div>

            <div className="bg-chaos-card border border-chaos-border rounded-xl overflow-hidden">
              <table className="w-full text-sm">
                <thead className="bg-slate-800/50">
                  <tr>
                    {['ID', 'User ID', 'Product', 'Qty', 'Price', 'Status', 'Created'].map(h => (
                      <th key={h} className="text-left px-4 py-3 text-xs text-slate-400 font-medium">{h}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {orders.map(o => (
                    <tr key={o.id} className="border-t border-chaos-border hover:bg-slate-800/30">
                      <td className="px-4 py-3 text-slate-400">{o.id}</td>
                      <td className="px-4 py-3 text-slate-300">{o.userId}</td>
                      <td className="px-4 py-3 text-white">{o.product}</td>
                      <td className="px-4 py-3 text-slate-300">{o.quantity}</td>
                      <td className="px-4 py-3 text-slate-300">${o.price}</td>
                      <td className="px-4 py-3">
                        <span className={`text-xs px-2 py-0.5 rounded ${
                          o.status === 'DELIVERED' ? 'bg-green-500/20 text-green-400' :
                          o.status === 'CANCELLED' ? 'bg-red-500/20 text-red-400' :
                          'bg-yellow-500/20 text-yellow-400'
                        }`}>{o.status}</span>
                      </td>
                      <td className="px-4 py-3 text-slate-400 text-xs">{new Date(o.createdAt).toLocaleDateString()}</td>
                    </tr>
                  ))}
                  {!orders.length && (
                    <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-500">No orders yet</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* EVENT STREAM TAB */}
        {tab === 'Event Stream' && <EventStreamPanel />}

        {/* CHAOS LAB TAB */}
        {tab === 'Chaos Lab' && (
          <div className="grid grid-cols-2 gap-6">
            <div className="space-y-6">
              <ChaosInjector onApplied={fetchStatus} />
              <AuditLog logs={auditLog} />
            </div>
            <div className="space-y-4">
              <h2 className="text-sm font-semibold text-slate-300">Live Service State</h2>
              <ServiceCard name="user-service" chaos={getChaosForService('user-service')} onInject={handleInject} />
              <ServiceCard name="order-service" chaos={getChaosForService('order-service')} onInject={handleInject} />
              <MetricsChart data={metrics} title="Response Time (ms)" />

              <div className="bg-chaos-card border border-chaos-border rounded-xl p-5">
                <h3 className="text-sm font-semibold text-slate-300 mb-3">Quick Scenarios</h3>
                <div className="space-y-2">
                  {[
                    { label: '🔴 Trip Circuit Breaker', cmd: { service: 'user-service', type: 'failure', enabled: true, latencyMs: 0, failureRate: 80 } },
                    { label: '🟡 Latency Spike (3s)', cmd: { service: 'all', type: 'latency', enabled: true, latencyMs: 3000, failureRate: 0 } },
                    { label: '⚫ Kill User Service', cmd: { service: 'user-service', type: 'service-down', enabled: true, latencyMs: 0, failureRate: 0 } },
                    { label: '✅ Reset Everything', cmd: { service: 'all', type: 'reset', enabled: false, latencyMs: 0, failureRate: 0 } },
                  ].map(({ label, cmd }) => (
                    <button key={label} onClick={async () => { await injectChaos(cmd); fetchStatus() }}
                      className="w-full text-left text-sm px-4 py-2.5 bg-slate-800 hover:bg-slate-700 border border-chaos-border rounded-lg text-slate-300 transition">
                      {label}
                    </button>
                  ))}
                </div>
              </div>
            </div>
          </div>
        )}
      </main>
    </div>
  )
}
