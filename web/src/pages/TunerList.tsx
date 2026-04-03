import { useQuery } from '@tanstack/react-query'
import { tunersApi, type TunerDTO } from '../api/client'

const STATUS_COLOR = {
  ENABLED: 'text-green-400',
  ERROR: 'text-red-400',
  DISABLED: 'text-gray-500',
  REMOVED: 'text-yellow-500',
} satisfies Record<TunerDTO['status'], string>

export function TunerList() {
  const { data: tuners = [], isLoading, error } = useQuery({
    queryKey: ['tuners'],
    queryFn: tunersApi.getAll,
    refetchInterval: 10_000,
  })

  if (isLoading) return <p className="text-gray-400">Loading…</p>
  if (error) return <p className="text-red-400">Failed to load tuners</p>

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold text-white">Tuners</h1>
        <span className="text-sm text-gray-400">{tuners.length} discovered</span>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {tuners.map(t => (
          <TunerCard key={t.id} tuner={t} />
        ))}
        {tuners.length === 0 && (
          <p className="text-gray-500 col-span-full">No tuners discovered</p>
        )}
      </div>
    </div>
  )
}

function TunerCard({ tuner: t }: { tuner: TunerDTO }) {
  const freqMhz = t.centerFrequencyHz != null
    ? (t.centerFrequencyHz / 1_000_000).toFixed(4)
    : 'N/A'
  const sampleMhz = t.sampleRate != null
    ? (t.sampleRate / 1_000_000).toFixed(2)
    : 'N/A'

  const statusColor = STATUS_COLOR[t.status] ?? 'text-gray-400'

  return (
    <div className="bg-gray-900 rounded-lg p-4 border border-gray-800 space-y-2">
      <div className="flex items-center justify-between">
        <span className="font-bold text-white truncate">{t.name ?? t.type}</span>
        <span className={`text-xs font-medium ${statusColor}`}>{t.status}</span>
      </div>
      <div className="text-xs text-gray-500">{t.type}</div>
      <div className="text-sm text-gray-400 space-y-1">
        <div>Center: <span className="text-gray-200">{freqMhz} MHz</span></div>
        <div>Sample rate: <span className="text-gray-200">{sampleMhz} MHz</span></div>
      </div>
    </div>
  )
}
