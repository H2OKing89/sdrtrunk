import { useQuery } from '@tanstack/react-query'
import { channelsApi, type ChannelDTO } from '../api/client'

export function ChannelList() {
  const { data: channels = [], isLoading, error } = useQuery({
    queryKey: ['channels'],
    queryFn: channelsApi.getAll,
    refetchInterval: 10_000,
  })

  if (isLoading) return <p className="text-gray-400">Loading…</p>
  if (error) return <p className="text-red-400">Failed to load channels</p>

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold text-white">Channels</h1>
        <span className="text-sm text-gray-400">{channels.length} total</span>
      </div>

      <div className="overflow-x-auto rounded-lg border border-gray-800">
        <table className="w-full text-sm">
          <thead className="bg-gray-900 text-gray-400 uppercase text-xs tracking-wide">
            <tr>
              <th className="px-4 py-3 text-left">Name</th>
              <th className="px-4 py-3 text-left">System / Site</th>
              <th className="px-4 py-3 text-left">Decoder</th>
              <th className="px-4 py-3 text-left">Frequency</th>
              <th className="px-4 py-3 text-left">State</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-800">
            {channels.map(ch => (
              <ChannelRow key={ch.id} channel={ch} />
            ))}
            {channels.length === 0 && (
              <tr>
                <td colSpan={5} className="px-4 py-8 text-center text-gray-500">
                  No channels configured
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  )
}

function ChannelRow({ channel: ch }: { channel: ChannelDTO }) {
  const freqMhz = ch.frequencyList.length > 0
    ? (ch.frequencyList[0] / 1_000_000).toFixed(4) + ' MHz'
    : '—'

  const systemSite = [ch.system, ch.site].filter(Boolean).join(' / ') || '—'

  return (
    <tr className="bg-gray-950 hover:bg-gray-900 transition-colors">
      <td className="px-4 py-3 text-white font-medium">{ch.name}</td>
      <td className="px-4 py-3 text-gray-400">{systemSite}</td>
      <td className="px-4 py-3 text-gray-400">{ch.decoderType ?? '—'}</td>
      <td className="px-4 py-3 text-gray-400">{freqMhz}</td>
      <td className="px-4 py-3">
        {ch.processing ? (
          <span className="inline-flex items-center gap-1 text-green-400">
            <span className="w-2 h-2 rounded-full bg-green-400 animate-pulse" />
            Active
          </span>
        ) : (
          <span className="text-gray-500">Idle</span>
        )}
      </td>
    </tr>
  )
}
