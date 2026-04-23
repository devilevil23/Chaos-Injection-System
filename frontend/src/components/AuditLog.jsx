import { Clock } from 'lucide-react'

export default function AuditLog({ logs }) {
  if (!logs?.length) return (
    <div className="bg-chaos-card border border-chaos-border rounded-xl p-5">
      <h3 className="text-sm font-semibold text-slate-300 mb-3 flex items-center gap-2">
        <Clock size={14} /> Audit Log
      </h3>
      <p className="text-slate-500 text-sm">No chaos commands issued yet.</p>
    </div>
  )

  return (
    <div className="bg-chaos-card border border-chaos-border rounded-xl p-5">
      <h3 className="text-sm font-semibold text-slate-300 mb-3 flex items-center gap-2">
        <Clock size={14} /> Audit Log
      </h3>
      <div className="space-y-2 max-h-64 overflow-y-auto">
        {[...logs].reverse().map((entry, i) => (
          <div key={i} className="text-xs border border-chaos-border rounded-lg p-3 bg-slate-800/50">
            <div className="flex justify-between text-slate-400 mb-1">
              <span className="font-mono">{new Date(entry.timestamp).toLocaleTimeString()}</span>
              <span className={`font-bold ${
                entry.command?.type === 'reset' ? 'text-green-400' :
                entry.command?.enabled ? 'text-red-400' : 'text-yellow-400'
              }`}>
                {entry.command?.type?.toUpperCase()} → {entry.command?.service}
              </span>
            </div>
            <div className="text-slate-500">
              {entry.results?.map((r, j) => (
                <span key={j} className={`mr-2 ${r.status === 'OK' ? 'text-green-400' : 'text-red-400'}`}>
                  {r.service}: {r.status}
                </span>
              ))}
            </div>
          </div>
        ))}
      </div>
    </div>
  )
}
