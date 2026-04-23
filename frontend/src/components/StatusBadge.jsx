export default function StatusBadge({ value, trueLabel = 'ON', falseLabel = 'OFF' }) {
  return (
    <span className={`px-2 py-0.5 rounded text-xs font-bold ${
      value ? 'bg-red-500/20 text-red-400 border border-red-500/40'
             : 'bg-green-500/20 text-green-400 border border-green-500/40'
    }`}>
      {value ? trueLabel : falseLabel}
    </span>
  )
}
