import StatusBadge from './StatusBadge'

export default function ServiceCard({ name, chaos, onInject }) {
  if (!chaos) return (
    <div className="bg-chaos-card border border-chaos-border rounded-xl p-5 animate-pulse">
      <div className="h-4 bg-slate-700 rounded w-1/2 mb-3" />
      <div className="h-3 bg-slate-700 rounded w-3/4" />
    </div>
  )

  return (
    <div className="bg-chaos-card border border-chaos-border rounded-xl p-5 space-y-4">
      <div className="flex items-center justify-between">
        <h3 className="font-semibold text-white capitalize">{name}</h3>
        <span className={`w-2.5 h-2.5 rounded-full ${chaos.serviceDown ? 'bg-red-500' : 'bg-green-500'}`} />
      </div>

      <div className="grid grid-cols-3 gap-2 text-sm">
        <div className="text-center">
          <div className="text-slate-400 text-xs mb-1">Latency</div>
          <StatusBadge value={chaos.latencyEnabled} />
          {chaos.latencyEnabled && (
            <div className="text-yellow-400 text-xs mt-1">{chaos.latencyMs}ms</div>
          )}
        </div>
        <div className="text-center">
          <div className="text-slate-400 text-xs mb-1">Failure</div>
          <StatusBadge value={chaos.failureEnabled} />
          {chaos.failureEnabled && (
            <div className="text-red-400 text-xs mt-1">{chaos.failureRate}%</div>
          )}
        </div>
        <div className="text-center">
          <div className="text-slate-400 text-xs mb-1">Down</div>
          <StatusBadge value={chaos.serviceDown} trueLabel="YES" falseLabel="NO" />
        </div>
      </div>

      <div className="flex gap-2 flex-wrap">
        <button
          onClick={() => onInject(name, 'latency', !chaos.latencyEnabled)}
          className="flex-1 text-xs py-1.5 rounded-lg bg-yellow-500/10 hover:bg-yellow-500/20 text-yellow-400 border border-yellow-500/30 transition"
        >
          {chaos.latencyEnabled ? 'Stop Latency' : 'Add Latency'}
        </button>
        <button
          onClick={() => onInject(name, 'failure', !chaos.failureEnabled)}
          className="flex-1 text-xs py-1.5 rounded-lg bg-red-500/10 hover:bg-red-500/20 text-red-400 border border-red-500/30 transition"
        >
          {chaos.failureEnabled ? 'Stop Failures' : 'Inject Failures'}
        </button>
        <button
          onClick={() => onInject(name, 'service-down', !chaos.serviceDown)}
          className={`flex-1 text-xs py-1.5 rounded-lg border transition ${
            chaos.serviceDown
              ? 'bg-green-500/10 hover:bg-green-500/20 text-green-400 border-green-500/30'
              : 'bg-slate-500/10 hover:bg-slate-500/20 text-slate-400 border-slate-500/30'
          }`}
        >
          {chaos.serviceDown ? 'Restore' : 'Kill Service'}
        </button>
      </div>
    </div>
  )
}
