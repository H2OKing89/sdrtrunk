import { useState, useEffect, useRef } from 'react'
import { useParams, Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { spectrumApi } from '../api/client'
import { CaptureViewButton } from '../components/common/CaptureViewButton'
import { useSpectrumStore } from '../store/spectrumStore'
import { useSpectrumStream } from '../hooks/useSpectrumStream'
import { SpectrumCanvas } from '../components/spectrum/SpectrumCanvas'
import { WaterfallCanvas } from '../components/spectrum/WaterfallCanvas'
import { SpectrumControls } from '../components/spectrum/SpectrumControls'

/** Stable module-scope selector — prevents creating a new arrow function on every render. */
const selectSetMeta = (s: ReturnType<typeof useSpectrumStore.getState>) => s.setMeta

function formatHz(hz: number): string {
  if (hz >= 1e9) return `${(hz / 1e9).toFixed(4)} GHz`
  if (hz >= 1e6) return `${(hz / 1e6).toFixed(4)} MHz`
  if (hz >= 1e3) return `${(hz / 1e3).toFixed(1)} kHz`
  return `${hz} Hz`
}

function buildSpectrumPath(tunerId: string): string {
  return `/spectrum/${encodeURIComponent(tunerId)}`
}

function decodeTunerRouteParam(tunerId: string | undefined): string | undefined {
  if (!tunerId) {
    return tunerId
  }

  try {
    return decodeURIComponent(tunerId)
  } catch {
    return tunerId
  }
}

/** Inner component — receives a resolved tunerId and streams its spectrum. */
function SpectrumDisplay({ tunerId, tunerName }: { tunerId: string; tunerName: string }) {
  const captureRef = useRef<HTMLDivElement>(null)
  const [minDb, setMinDb] = useState(-120)
  const [maxDb, setMaxDb] = useState(0)
  const [smoothing, setSmoothing] = useState(0.6)

  const status = useSpectrumStore((s) => s.status)
  const meta = useSpectrumStore((s) => s.meta)
  const latestFrame = useSpectrumStore((s) => s.latestFrame)

  // Initialise meta from the REST response on first render
  const setMeta = useSpectrumStore(selectSetMeta)

  const { data: tunerInfo } = useQuery({
    queryKey: ['spectrum', tunerId],
    queryFn: () => spectrumApi.getTuner(tunerId),
    staleTime: 5_000,
    enabled: !!tunerId,
  })

  const tunerInfoTunerId = tunerInfo?.tunerId
  const tunerInfoTunerName = tunerInfo?.tunerName
  const tunerInfoCenterFrequencyHz = tunerInfo?.centerFrequencyHz
  const tunerInfoSampleRateHz = tunerInfo?.sampleRateHz
  const tunerInfoBinCount = tunerInfo?.binCount
  const tunerInfoFrameRate = tunerInfo?.frameRate

  useEffect(() => {
    if (
      tunerInfoTunerId == null
      || tunerInfoTunerName == null
      || tunerInfoCenterFrequencyHz == null
      || tunerInfoSampleRateHz == null
      || tunerInfoBinCount == null
      || tunerInfoFrameRate == null
    ) {
      return
    }

    setMeta({
      tunerId: tunerInfoTunerId,
      tunerName: tunerInfoTunerName,
      centerFrequencyHz: tunerInfoCenterFrequencyHz,
      sampleRateHz: tunerInfoSampleRateHz,
      binCount: tunerInfoBinCount,
      frameRate: tunerInfoFrameRate,
    })
  }, [
    setMeta,
    tunerInfoBinCount,
    tunerInfoCenterFrequencyHz,
    tunerInfoFrameRate,
    tunerInfoSampleRateHz,
    tunerInfoTunerId,
    tunerInfoTunerName,
  ])

  // Connect the binary WebSocket
  useSpectrumStream(tunerId)

  const displayMeta = meta ?? { tunerName, centerFrequencyHz: 0, sampleRateHz: 0 }
  const centerHz = latestFrame?.centerFrequencyHz ?? displayMeta.centerFrequencyHz
  const sampleRate = latestFrame?.sampleRateHz ?? displayMeta.sampleRateHz

  return (
    <div ref={captureRef} className="flex flex-col gap-3 h-full">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-xl font-semibold text-white">{tunerName}</h1>
          <p className="text-sm text-gray-400">
            {centerHz > 0 ? formatHz(centerHz) : '—'}{' '}
            {sampleRate > 0 && (
              <span className="text-gray-500">· {formatHz(sampleRate)} BW</span>
            )}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <CaptureViewButton targetRef={captureRef} fileName={`spectrum-${tunerId}`} />
          <span
            className={`rounded-full px-2 py-1 text-xs font-medium uppercase tracking-wide ${
              status === 'connected'
                ? 'bg-emerald-950 text-emerald-300 border border-emerald-800'
                : status === 'connecting'
                ? 'bg-amber-950 text-amber-300 border border-amber-800'
                : 'bg-red-950 text-red-300 border border-red-800'
            }`}
          >
            {status}
          </span>
        </div>
      </div>

      {/* Controls */}
      <SpectrumControls
        minDb={minDb}
        maxDb={maxDb}
        smoothing={smoothing}
        onMinDbChange={(v) => { setMinDb(v); setMaxDb((prev) => Math.max(prev, v + 1)) }}
        onMaxDbChange={(v) => { setMaxDb(v); setMinDb((prev) => Math.min(prev, v - 1)) }}
        onSmoothingChange={setSmoothing}
      />

      {/* Spectrum line — fixed height */}
      <div className="rounded border border-gray-800 overflow-hidden" style={{ height: '180px' }}>
        <SpectrumCanvas
          minDb={minDb}
          maxDb={maxDb}
          smoothing={smoothing}
          className="w-full h-full"
        />
      </div>

      {/* Waterfall — takes remaining space */}
      <div className="rounded border border-gray-800 overflow-hidden flex-1 min-h-0">
        <WaterfallCanvas
          minDb={minDb}
          maxDb={maxDb}
          className="w-full h-full"
        />
      </div>
    </div>
  )
}

/**
 * Route-level page for `/spectrum` and `/spectrum/:tunerId`.
 *
 * When no tunerId is provided in the route the page fetches the tuner list and picks the
 * first available one. A sidebar allows navigating between tuners.
 */
export function SpectrumView() {
  const { tunerId: routeTunerId } = useParams<{ tunerId?: string }>()
  const decodedRouteTunerId = decodeTunerRouteParam(routeTunerId)

  const { data: tuners = [], isLoading } = useQuery({
    queryKey: ['spectrum', 'tuners'],
    queryFn: spectrumApi.listTuners,
    staleTime: 10_000,
    refetchInterval: 30_000,
  })

  const activeTunerId = decodedRouteTunerId ?? tuners[0]?.tunerId ?? null
  const activeTuner = tuners.find((t) => t.tunerId === activeTunerId)

  if (isLoading) {
    return <div className="text-gray-400 p-6">Loading tuners…</div>
  }

  if (tuners.length === 0) {
    return (
      <div className="text-gray-400 p-6">
        No active tuners found. Start a tuner in sdrtrunk and refresh.
      </div>
    )
  }

  return (
    <div className="flex gap-4 h-full min-h-0">
      {/* Tuner selector sidebar (shown only when multiple tuners) */}
      {tuners.length > 1 && (
        <aside className="w-44 shrink-0 flex flex-col gap-1">
          <p className="text-xs text-gray-500 uppercase tracking-wide mb-1">Tuners</p>
          {tuners.map((t) => (
            <Link
              key={t.tunerId}
              to={buildSpectrumPath(t.tunerId)}
              className={`block px-3 py-2 rounded text-sm truncate transition-colors ${
                t.tunerId === activeTunerId
                  ? 'bg-cyan-900 text-cyan-200'
                  : 'text-gray-400 hover:text-white hover:bg-gray-800'
              }`}
            >
              {t.tunerName}
            </Link>
          ))}
        </aside>
      )}

      {/* Main display area */}
      <div className="flex-1 min-w-0 min-h-0">
        {activeTunerId && activeTuner ? (
          <SpectrumDisplay
            key={activeTunerId}
            tunerId={activeTunerId}
            tunerName={activeTuner.tunerName}
          />
        ) : (
          <div className="text-gray-400">Tuner not found.</div>
        )}
      </div>
    </div>
  )
}
