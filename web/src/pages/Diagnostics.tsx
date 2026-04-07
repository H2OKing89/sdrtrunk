import { useEffect, useRef, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { systemApi, diagnosticsApi } from '../api/client'

const MAX_HISTORY = 60 // keep last 60 samples (~5 min at 5-second intervals)

function formatPercent(value: number | null | undefined) {
  return typeof value === 'number' && Number.isFinite(value) ? `${value.toFixed(1)}%` : 'N/A'
}

interface Sample {
  t: number
  cpu: number
  heapPct: number
  threads: number
}

export function Diagnostics() {
  const [history, setHistory] = useState<Sample[]>([])

  const { data: status, isLoading: statusLoading, error: statusError } = useQuery({
    queryKey: ['system', 'status'],
    queryFn: systemApi.getStatus,
    refetchInterval: 5_000,
  })

  const { data: resources, isLoading: resourcesLoading, error: resourcesError } = useQuery({
    queryKey: ['system', 'resources'],
    queryFn: systemApi.getResources,
    refetchInterval: 5_000,
  })

  const { data: info } = useQuery({
    queryKey: ['system', 'info'],
    queryFn: systemApi.getInfo,
    staleTime: Infinity,
  })

  // append new sample whenever status updates
  useEffect(() => {
    if (!resources) return
    const sample: Sample = {
      t: Date.now(),
      cpu: Number.isFinite(resources.cpuPercent) ? resources.cpuPercent : 0,
      heapPct: resources.heapTotalMb > 0 ? (resources.heapUsedMb / resources.heapTotalMb) * 100 : 0,
      threads: resources.threadCount,
    }
    setHistory(prev => [...prev.slice(-(MAX_HISTORY - 1)), sample])
  }, [resources])

  if (statusLoading || resourcesLoading) return <p className="text-gray-400">Loading…</p>
  if (statusError || resourcesError) return <p className="text-red-400">Failed to load system diagnostics</p>

  const uptimeHours = status ? Math.floor(status.uptimeSeconds / 3600) : 0
  const uptimeMins  = status ? Math.floor((status.uptimeSeconds % 3600) / 60) : 0
  const uptimeSecs  = status ? Math.floor(status.uptimeSeconds % 60) : 0

  return (
    <div className="space-y-6">
      <h1 className="text-xl font-bold text-white">Diagnostics</h1>

      {/* current snapshot */}
      {status && resources && (
        <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-4 gap-4">
          <ValueCard label="CPU" value={formatPercent(resources.cpuPercent)} accent="text-yellow-400" />
          <ValueCard label="Heap Used" value={`${resources.heapUsedMb} MB`} />
          <ValueCard label="Heap Total" value={`${resources.heapTotalMb} MB`} />
          <ValueCard label="Threads" value={resources.threadCount} />
          <ValueCard label="Active Channels" value={status.activeChannels} accent="text-green-400" />
          <ValueCard label="Active Tuners" value={status.activeTuners} accent="text-blue-400" />
          <ValueCard label="Uptime" value={`${uptimeHours}h ${uptimeMins}m ${uptimeSecs}s`} />
        </div>
      )}

      {/* rolling CPU chart */}
      <div className="bg-gray-900 rounded-lg border border-gray-800 p-4">
        <p className="text-xs text-gray-500 uppercase tracking-wide mb-3">CPU % (last {MAX_HISTORY} samples)</p>
        <Sparkline values={history.map(s => s.cpu)} max={100} color="#facc15" />
      </div>

      {/* rolling heap chart */}
      <div className="bg-gray-900 rounded-lg border border-gray-800 p-4">
        <p className="text-xs text-gray-500 uppercase tracking-wide mb-3">Heap usage % (last {MAX_HISTORY} samples)</p>
        <Sparkline values={history.map(s => s.heapPct)} max={100} color="#60a5fa" />
      </div>

      {/* system info */}
      {info && (
        <div className="bg-gray-900 rounded-lg p-4 border border-gray-800 text-sm text-gray-400 space-y-1">
          <div><span className="text-gray-300 font-medium">Version:</span> {info.version}</div>
          <div><span className="text-gray-300 font-medium">JVM:</span> {info.jvm} ({info.jvmVendor})</div>
          <div><span className="text-gray-300 font-medium">OS:</span> {info.os}</div>
          <div>
            <span className="text-gray-300 font-medium">Started:</span>{' '}
            {new Date(info.startTimeEpochMs).toLocaleString()}
          </div>
        </div>
      )}

      {/* Report downloads */}
      <ReportDownloads />

      {/* Log viewer */}
      <LogViewer />
    </div>
  )
}

function ValueCard({ label, value, accent = 'text-white' }: {
  label: string
  value: string | number
  accent?: string
}) {
  return (
    <div className="bg-gray-900 rounded-lg p-4 border border-gray-800">
      <div className="text-xs text-gray-500 uppercase tracking-wide mb-1">{label}</div>
      <div className={`text-2xl font-bold ${accent}`}>{value}</div>
    </div>
  )
}

/** Simple SVG sparkline for an array of 0-max values */
function Sparkline({ values, max, color }: { values: number[]; max: number; color: string }) {
  const width = 600
  const height = 60
  const count = values.length

  if (count < 2) {
    return <div className="h-16 flex items-center justify-center text-gray-600 text-sm">Collecting data…</div>
  }

  const step = width / (MAX_HISTORY - 1)
  // Pad left with empty steps so the line grows from right as samples arrive
  const offset = MAX_HISTORY - count
  const safeDenom = Math.max(1, max)

  const pts = values
    .map((v, i) => {
      const x = (offset + i) * step
      const safeValue = Number.isFinite(v) ? Math.max(0, Math.min(max, v)) : 0
      const y = height - (safeValue / safeDenom) * height
      return `${x},${y}`
    })
    .join(' ')

  const latestVal = values[values.length - 1]

  return (
    <div className="relative">
      <svg viewBox={`0 0 ${width} ${height}`} className="w-full" preserveAspectRatio="none" style={{ height: 64 }}>
        {/* Grid lines at 25%, 50%, 75% */}
        {[25, 50, 75].map(pct => (
          <line
            key={pct}
            x1={0} y1={height - (pct / 100) * height}
            x2={width} y2={height - (pct / 100) * height}
            stroke="#1f2937" strokeWidth={1}
          />
        ))}
        <polyline points={pts} fill="none" stroke={color} strokeWidth={1.5} />
      </svg>
      <div className="absolute right-0 top-0 text-xs font-mono" style={{ color }}>
        {formatPercent(latestVal)}
      </div>
    </div>
  )
}

// ── Report Downloads ──────────────────────────────────────────────────────────

function ReportDownloads() {
  const [processingBusy, setProcessingBusy] = useState(false)
  const [threadBusy, setThreadBusy] = useState(false)
  const [err, setErr] = useState<string | null>(null)
  const revokeCleanupRef = useRef<(() => void) | null>(null)

  useEffect(() => {
    return () => {
      revokeCleanupRef.current?.()
      revokeCleanupRef.current = null
    }
  }, [])

  function triggerDownload(blob: Blob, prefix: string) {
    revokeCleanupRef.current?.()

    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `${prefix}-${Date.now()}.log`
    document.body.appendChild(a)
    a.click()
    document.body.removeChild(a)

    let revoked = false
    let revokeTimer: ReturnType<typeof setTimeout> | null = null

    const cleanupListeners = () => {
      document.removeEventListener('visibilitychange', onVisibilityChange)
      window.removeEventListener('focus', onWindowFocus)
    }

    const revoke = () => {
      if (revoked) {
        return
      }

      revoked = true
      cleanupListeners()

      if (revokeTimer !== null) {
        clearTimeout(revokeTimer)
      }

      URL.revokeObjectURL(url)
      revokeCleanupRef.current = null
    }

    const onVisibilityChange = () => {
      if (document.visibilityState === 'visible') {
        revoke()
      }
    }

    const onWindowFocus = () => {
      revoke()
    }

    document.addEventListener('visibilitychange', onVisibilityChange)
    window.addEventListener('focus', onWindowFocus)
    revokeTimer = setTimeout(revoke, 10_000)
    revokeCleanupRef.current = revoke
  }

  async function downloadProcessing() {
    setErr(null)
    setProcessingBusy(true)
    try {
      const blob = await diagnosticsApi.downloadProcessingReport()
      triggerDownload(blob, 'processing-report')
    } catch (error) {
      console.error('downloadProcessing error', error)
      setErr('Failed to generate processing report')
    } finally {
      setProcessingBusy(false)
    }
  }

  async function downloadThreadDump() {
    setErr(null)
    setThreadBusy(true)
    try {
      const blob = await diagnosticsApi.downloadThreadDump()
      triggerDownload(blob, 'thread-dump')
    } catch (error) {
      console.error('downloadThreadDump error', error)
      setErr('Failed to generate thread dump')
    } finally {
      setThreadBusy(false)
    }
  }

  return (
    <div className="bg-gray-900 border border-gray-800 rounded-lg p-4 space-y-3">
      <p className="text-sm font-semibold text-gray-300">Diagnostic Reports</p>
      <div className="flex gap-3 flex-wrap">
        <button
          onClick={downloadProcessing}
          disabled={processingBusy}
          className="px-4 py-2 bg-blue-700 hover:bg-blue-600 disabled:opacity-50 text-white text-sm rounded-md font-medium"
        >
          {processingBusy ? 'Generating…' : 'Download Processing Report'}
        </button>
        <button
          onClick={downloadThreadDump}
          disabled={threadBusy}
          className="px-4 py-2 bg-purple-700 hover:bg-purple-600 disabled:opacity-50 text-white text-sm rounded-md font-medium"
        >
          {threadBusy ? 'Generating…' : 'Download Thread Dump'}
        </button>
      </div>
      {err && <p className="text-red-400 text-xs">{err}</p>}
    </div>
  )
}

// ── Log Viewer ────────────────────────────────────────────────────────────────

function LogViewer() {
  const [filter, setFilter] = useState('')
  const [debouncedFilter, setDebouncedFilter] = useState('')
  const [lines, setLines] = useState(200)

  useEffect(() => {
    const handle = window.setTimeout(() => {
      setDebouncedFilter(filter)
    }, 300)

    return () => {
      window.clearTimeout(handle)
    }
  }, [filter])

  const { data: logLines = [], refetch, isFetching } = useQuery({
    queryKey: ['diagnostics', 'logs', lines, debouncedFilter],
    queryFn: () => diagnosticsApi.getLogs(lines, debouncedFilter || undefined),
    refetchInterval: false,
  })

  return (
    <div className="bg-gray-900 border border-gray-800 rounded-lg p-4 space-y-3">
      <div className="flex items-center gap-3 flex-wrap">
        <p className="text-sm font-semibold text-gray-300">Log Viewer</p>
        <input
          type="text"
          value={filter}
          onChange={e => setFilter(e.target.value)}
          placeholder="Filter…"
          className="flex-1 min-w-40 max-w-xs bg-gray-800 border border-gray-700 text-gray-200 text-sm rounded px-3 py-1 focus:outline-none focus:border-blue-500"
        />
        <select
          value={lines}
          onChange={e => setLines(Number(e.target.value))}
          className="bg-gray-800 border border-gray-700 text-gray-300 text-sm rounded px-2 py-1"
        >
          {[50, 100, 200, 500].map(n => (
            <option key={n} value={n}>{n} lines</option>
          ))}
        </select>
        <button
          onClick={() => { void refetch() }}
          disabled={isFetching}
          className="px-3 py-1 bg-gray-700 hover:bg-gray-600 disabled:opacity-50 text-white text-sm rounded font-medium"
        >
          {isFetching ? 'Loading…' : 'Refresh'}
        </button>
      </div>

      {isFetching
        ? null
        : logLines.length === 0
          ? <p className="text-gray-600 text-xs">No log lines found for the current filter.</p>
        : (
          <pre className="text-xs text-gray-400 font-mono bg-black/30 rounded p-3 max-h-80 overflow-auto whitespace-pre-wrap break-all">
            {logLines.join('\n')}
          </pre>
        )
      }
    </div>
  )
}
