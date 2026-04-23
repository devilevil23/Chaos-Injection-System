import axios from 'axios'

// All requests go through Vite proxy — no direct cross-origin calls
const gateway = axios.create({ baseURL: '' })
const chaosApi = axios.create({ baseURL: '' })

// Attach JWT if present
gateway.interceptors.request.use(cfg => {
  const token = localStorage.getItem('token')
  if (token) cfg.headers.Authorization = `Bearer ${token}`
  return cfg
})

// On 401, clear stale token so the login modal re-appears
gateway.interceptors.response.use(
  res => res,
  err => {
    if (err.response?.status === 401) {
      localStorage.removeItem('token')
      window.location.reload()
    }
    return Promise.reject(err)
  }
)

// Auth
export const login = (username, password) =>
  gateway.post('/api/auth/login', { username, password })

// Chaos control (proxied to :8083)
export const getChaosStatus = () => chaosApi.get('/chaos/status')
export const injectChaos = (command) => chaosApi.post('/chaos/inject', command)
export const resetAllChaos = () => chaosApi.post('/chaos/reset-all')
export const getAuditLog = () => chaosApi.get('/chaos/audit')

// Event-driven observability (CDC + Kafka backlog)
export const getCdcStats = () => chaosApi.get('/chaos/cdc/stats')
export const getBacklogStatus = () => chaosApi.get('/chaos/backlog/status')
export const startBacklog = (total = 1000, ratePerSecond = 100) =>
  chaosApi.post(`/chaos/backlog/start?total=${total}&ratePerSecond=${ratePerSecond}`)
export const stopBacklog = () => chaosApi.post('/chaos/backlog/stop')
export const publishChaos = (command) => chaosApi.post('/chaos/publish', command)

// Services (proxied to :8080 gateway)
export const getUsers = () => gateway.get('/api/users')
export const createUser = (data) => gateway.post('/api/users', data)
export const getOrders = () => gateway.get('/api/orders')
export const createOrder = (data) => gateway.post('/api/orders', data)

// Health
export const getHealth = () => gateway.get('/actuator/health')
