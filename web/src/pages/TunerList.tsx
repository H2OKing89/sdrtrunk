import { cloneElement, isValidElement, useEffect, useMemo, useRef, useState, type ReactElement, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getApiErrorMessage, tunersApi, type TunerDTO } from '../api/client'
import { ConfirmationModal } from '../components/common/ConfirmationModal'
import { useDirtyGuard } from '../hooks/useDirtyGuard'
import { useStompSubscription } from '../hooks/useStompSubscription'

const STATUS_COLOR: Record<string, string> = {
  ENABLED: 'text-green-400',
  ERROR: 'text-red-400',
  DISABLED: 'text-gray-500',
  REMOVED: 'text-yellow-500',
}

const RSP_AGC_OPTIONS = ['ENABLE', 'DISABLE'] as const
const RSP2_ANTENNA_OPTIONS = ['ANT_A', 'ANT_B', 'HIGH_Z'] as const

interface TunerHardwareFormState {
  frequencyCorrection: string
  biasTEnabled: boolean
  lnaGain: string
  ifGain: string
  mixerGain: string
  lnaAgc: boolean
  mixerAgc: boolean
  agcMode: string
  basebandGainReduction: string
  antennaSelection: string
}

function formatFrequencyMhz(frequencyHz: number | null | undefined, digits = 4): string {
  if (frequencyHz == null) {
    return 'N/A'
  }

  return (frequencyHz / 1_000_000).toFixed(digits)
}

function toFrequencyInputValue(frequencyHz: number | null | undefined): string {
  if (frequencyHz == null) {
    return ''
  }

  return (frequencyHz / 1_000_000).toFixed(6).replace(/\.?0+$/, '')
}

function parseFrequencyMhzInput(value: string): number | null {
  const parsed = Number(value.trim())

  if (!Number.isFinite(parsed) || parsed <= 0) {
    return null
  }

  return Math.round(parsed * 1_000_000)
}

function parseIntegerInput(value: string): number | null {
  const parsed = Number.parseInt(value.trim(), 10)
  return Number.isInteger(parsed) ? parsed : null
}

function parseEnumValue<T extends readonly string[]>(value: string, options: T): T[number] | null {
  return options.includes(value as T[number]) ? (value as T[number]) : null
}

function buildSpectrumPath(tunerId: string): string {
  return `/spectrum/${encodeURIComponent(tunerId)}`
}

function createHardwareFormState(tuner: TunerDTO): TunerHardwareFormState {
  return {
    frequencyCorrection: tuner.frequencyCorrection?.toString() ?? '',
    biasTEnabled: tuner.biasTEnabled ?? false,
    lnaGain: tuner.lnaGain?.toString() ?? '',
    ifGain: tuner.ifGain?.toString() ?? '',
    mixerGain: tuner.mixerGain?.toString() ?? '',
    lnaAgc: tuner.lnaAgc ?? false,
    mixerAgc: tuner.mixerAgc ?? false,
    agcMode: tuner.agcMode ?? 'DISABLE',
    basebandGainReduction: tuner.basebandGainReduction?.toString() ?? '',
    antennaSelection: tuner.antennaSelection ?? 'ANT_A',
  }
}

function hasHardwareControls(tuner: TunerDTO): boolean {
  return [
    tuner.frequencyCorrection,
    tuner.biasTEnabled,
    tuner.lnaGain,
    tuner.ifGain,
    tuner.mixerGain,
    tuner.lnaAgc,
    tuner.mixerAgc,
    tuner.agcMode,
    tuner.basebandGainReduction,
    tuner.antennaSelection,
  ].some((value) => value != null)
}

function patchTunerList(existing: TunerDTO[] | undefined, updated: TunerDTO): TunerDTO[] | undefined {
  return existing?.map((tuner) => tuner.id === updated.id ? updated : tuner)
}

export function TunerList() {
  const queryClient = useQueryClient()
  const { data: tuners = [], isPending, error } = useQuery({
    queryKey: ['tuners'],
    queryFn: tunersApi.getAll,
    refetchInterval: 10_000,
  })

  const [showAddRecording, setShowAddRecording] = useState(false)
  const [recordingPath, setRecordingPath] = useState('')
  const [recordingFreq, setRecordingFreq] = useState('')
  const [addRecordingError, setAddRecordingError] = useState<string | null>(null)

  // Live tuner state pushed every ~5 s
  useStompSubscription('/topic/tuners/state', msg => {
    try {
      const snapshot = JSON.parse(msg.body) as TunerDTO[]
      queryClient.setQueryData<TunerDTO[]>(['tuners'], snapshot)
    } catch (error) {
      if (import.meta.env.DEV) {
        console.warn('TunerList: malformed STOMP message on /topic/tuners/state', msg.body, error)
      }
    }
  })

  const addRecordingMutation = useMutation({
    mutationFn: () => {
      const freqHz = recordingFreq.trim()
        ? parseFrequencyMhzInput(recordingFreq)
        : undefined
      if (recordingFreq.trim() && freqHz == null) {
        return Promise.reject(new Error('Invalid center frequency — enter a value in MHz (e.g. 856.1875)'))
      }
      return tunersApi.addRecordingTuner(recordingPath.trim(), freqHz ?? undefined)
    },
    onMutate: () => setAddRecordingError(null),
    onSuccess: (newTuner) => {
      queryClient.setQueryData<TunerDTO[]>(['tuners'], (existing = []) => [...existing, newTuner])
      setRecordingPath('')
      setRecordingFreq('')
      setShowAddRecording(false)
    },
    onError: (err: unknown) => {
      setAddRecordingError(err instanceof Error ? err.message : getApiErrorMessage(err, 'Failed to add recording tuner.'))
    },
  })

  if (isPending) return <p className="text-gray-400">Loading…</p>
  if (error) return <p className="text-red-400">Failed to load tuners</p>

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-xl font-bold text-white">Tuners</h1>
          <p className="mt-1 text-sm text-gray-500">
            Retune, enable, and adjust supported device controls without leaving the tuner surface.
          </p>
        </div>
        <div className="flex items-center gap-3">
          <span className="text-sm text-gray-400">{tuners.length} discovered</span>
          <button
            onClick={() => {
              setShowAddRecording(v => !v)
              setAddRecordingError(null)
            }}
            className="px-3 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded"
          >
            {showAddRecording ? 'Cancel' : '+ Recording Tuner'}
          </button>
        </div>
      </div>

      {showAddRecording && (
        <div className="rounded-lg border border-blue-700 bg-gray-900 p-4 space-y-3">
          <h2 className="text-white font-semibold text-sm">Add Recording Tuner (WAV file)</h2>
          {addRecordingError && <p className="text-red-400 text-sm">{addRecordingError}</p>}
          <div>
            <label className="block text-xs text-gray-400 mb-1">WAV File Path *</label>
            <input
              value={recordingPath}
              onChange={e => setRecordingPath(e.target.value)}
              placeholder="/path/to/recording.wav"
              className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm font-mono"
            />
          </div>
          <div>
            <label className="block text-xs text-gray-400 mb-1">Center Frequency (MHz, optional)</label>
            <input
              value={recordingFreq}
              onChange={e => setRecordingFreq(e.target.value)}
              placeholder="856.1875"
              className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
            />
            <p className="text-xs text-gray-500 mt-1">Leave blank to use the frequency embedded in the WAV file header.</p>
          </div>
          <div className="flex gap-2">
            <button
              onClick={() => addRecordingMutation.mutate()}
              disabled={addRecordingMutation.isPending || !recordingPath.trim()}
              className="px-4 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded disabled:opacity-50"
            >
              {addRecordingMutation.isPending ? 'Adding…' : 'Add'}
            </button>
            <button
              onClick={() => {
                setShowAddRecording(false)
                setRecordingPath('')
                setRecordingFreq('')
                setAddRecordingError(null)
              }}
              className="px-4 py-1.5 bg-gray-700 hover:bg-gray-600 text-white text-sm rounded"
            >
              Cancel
            </button>
          </div>
        </div>
      )}

      <div className="space-y-4">
        {tuners.map((tuner) => (
          <TunerCard key={tuner.id} tuner={tuner} />
        ))}
        {tuners.length === 0 && (
          <p className="rounded-lg border border-gray-800 bg-gray-900 p-6 text-gray-500">No tuners discovered</p>
        )}
      </div>
    </div>
  )
}

function TunerCard({ tuner }: { tuner: TunerDTO }) {
  const queryClient = useQueryClient()
  const [showControls, setShowControls] = useState(false)
  const [frequencyInput, setFrequencyInput] = useState(() => toFrequencyInputValue(tuner.centerFrequencyHz))
  const [hardwareForm, setHardwareForm] = useState<TunerHardwareFormState>(() => createHardwareFormState(tuner))
  const [isDirty, setIsDirty] = useState(false)
  const [errorMessage, setErrorMessage] = useState<string | null>(null)
  const wasControlsOpenRef = useRef(showControls)

  const { navigationConfirmOpen, confirmNavigation, cancelNavigation } = useDirtyGuard(isDirty)

  const statusColor = STATUS_COLOR[tuner.status] ?? 'text-gray-400'
  const canMutate = tuner.status !== 'REMOVED'
  const hasAdvancedControls = hasHardwareControls(tuner)
  const fieldIdPrefix = `tuner-${tuner.id.replace(/[^a-zA-Z0-9_-]/g, '-')}`

  const tunerFingerprint = useMemo(() => ({
    centerFrequencyHz: tuner.centerFrequencyHz,
    frequencyCorrection: tuner.frequencyCorrection,
    biasTEnabled: tuner.biasTEnabled,
    lnaGain: tuner.lnaGain,
    ifGain: tuner.ifGain,
    mixerGain: tuner.mixerGain,
    lnaAgc: tuner.lnaAgc,
    mixerAgc: tuner.mixerAgc,
    agcMode: tuner.agcMode,
    basebandGainReduction: tuner.basebandGainReduction,
    antennaSelection: tuner.antennaSelection,
  }), [
    tuner.centerFrequencyHz,
    tuner.frequencyCorrection,
    tuner.biasTEnabled,
    tuner.lnaGain,
    tuner.ifGain,
    tuner.mixerGain,
    tuner.lnaAgc,
    tuner.mixerAgc,
    tuner.agcMode,
    tuner.basebandGainReduction,
    tuner.antennaSelection,
  ])

  useEffect(() => {
    const justOpened = showControls && !wasControlsOpenRef.current
    wasControlsOpenRef.current = showControls

    if (!showControls) {
      if (isDirty) {
        setIsDirty(false)
      }
      return
    }

    if (justOpened || !isDirty) {
      setFrequencyInput(toFrequencyInputValue(tuner.centerFrequencyHz))
      setHardwareForm(createHardwareFormState(tuner))
      if (isDirty) {
        setIsDirty(false)
      }
    }
  }, [
    showControls,
    isDirty,
    tunerFingerprint,
  ])

  function syncUpdatedTuner(updated: TunerDTO) {
    queryClient.setQueryData<TunerDTO[]>(['tuners'], (existing) => patchTunerList(existing, updated))
    setFrequencyInput(toFrequencyInputValue(updated.centerFrequencyHz))
    setHardwareForm(createHardwareFormState(updated))
    setIsDirty(false)
  }

  function updateHardwareFormField<K extends keyof TunerHardwareFormState>(
    field: K,
    value: TunerHardwareFormState[K],
  ) {
    setHardwareForm((current) => ({ ...current, [field]: value }))
    setIsDirty(true)
  }

  const enabledMutation = useMutation({
    mutationFn: (enabled: boolean) => tunersApi.setEnabled(tuner.id, enabled),
    onMutate: () => setErrorMessage(null),
    onSuccess: syncUpdatedTuner,
    onError: (error: unknown) => {
      setErrorMessage(getApiErrorMessage(error, 'Failed to update tuner state.'))
    },
  })

  const frequencyMutation = useMutation({
    mutationFn: (frequencyHz: number) => tunersApi.setFrequency(tuner.id, frequencyHz),
    onMutate: () => setErrorMessage(null),
    onSuccess: syncUpdatedTuner,
    onError: (error: unknown) => {
      setErrorMessage(getApiErrorMessage(error, 'Failed to retune tuner.'))
    },
  })

  const hardwareMutation = useMutation({
    mutationFn: (request: Partial<TunerDTO>) => tunersApi.update(tuner.id, request),
    onMutate: () => setErrorMessage(null),
    onSuccess: syncUpdatedTuner,
    onError: (error: unknown) => {
      setErrorMessage(getApiErrorMessage(error, 'Failed to update tuner controls.'))
    },
  })

  const isRecordingTuner = tuner.recordingPath != null

  const removeRecordingMutation = useMutation({
    mutationFn: () => tunersApi.removeRecordingTuner(tuner.id),
    onMutate: () => setErrorMessage(null),
    onSuccess: () => {
      queryClient.setQueryData<TunerDTO[]>(['tuners'], (existing = []) =>
        existing.filter(t => t.id !== tuner.id)
      )
    },
    onError: (error: unknown) => {
      setErrorMessage(getApiErrorMessage(error, 'Failed to remove recording tuner.'))
    },
  })

  function toggleControls() {
    if (showControls) {
      setIsDirty(false)
    }

    setErrorMessage(null)

    setShowControls((current) => !current)
  }

  function handleFrequencySave() {
    const frequencyHz = parseFrequencyMhzInput(frequencyInput)

    if (frequencyHz == null) {
      setErrorMessage('Enter a positive center frequency in MHz.')
      return
    }

    frequencyMutation.mutate(frequencyHz)
  }

  function handleHardwareSave() {
    const requireIntegerField = (value: string, fieldName: string): number | null => {
      const parsed = parseIntegerInput(value)
      if (parsed == null) {
        setErrorMessage(`${fieldName} must be an integer.`)
        return null
      }
      return parsed
    }

    const request: Partial<TunerDTO> = {}

    if (tuner.frequencyCorrection != null) {
      if (hardwareForm.frequencyCorrection.trim() === '') {
        setErrorMessage('Frequency correction must be a valid number.')
        return
      }
      const value = Number(hardwareForm.frequencyCorrection)
      if (!Number.isFinite(value)) {
        setErrorMessage('Frequency correction must be a valid number.')
        return
      }
      request.frequencyCorrection = value
    }

    if (tuner.biasTEnabled != null) {
      request.biasTEnabled = hardwareForm.biasTEnabled
    }

    if (tuner.lnaGain != null) {
      const value = requireIntegerField(hardwareForm.lnaGain, 'LNA gain')
      if (value == null) {
        return
      }
      request.lnaGain = value
    }

    if (tuner.ifGain != null) {
      const value = requireIntegerField(hardwareForm.ifGain, 'IF gain')
      if (value == null) {
        return
      }
      request.ifGain = value
    }

    if (tuner.mixerGain != null) {
      const value = requireIntegerField(hardwareForm.mixerGain, 'Mixer gain')
      if (value == null) {
        return
      }
      request.mixerGain = value
    }

    if (tuner.lnaAgc != null) {
      request.lnaAgc = hardwareForm.lnaAgc
    }

    if (tuner.mixerAgc != null) {
      request.mixerAgc = hardwareForm.mixerAgc
    }

    if (tuner.agcMode != null) {
      const agcMode = parseEnumValue(hardwareForm.agcMode, RSP_AGC_OPTIONS)
      if (agcMode == null) {
        setErrorMessage('AGC mode must be ENABLE or DISABLE.')
        return
      }
      request.agcMode = agcMode
    }

    if (tuner.basebandGainReduction != null) {
      const value = requireIntegerField(hardwareForm.basebandGainReduction, 'Baseband gain reduction')
      if (value == null) {
        return
      }
      request.basebandGainReduction = value
    }

    if (tuner.antennaSelection != null) {
      const antennaSelection = parseEnumValue(hardwareForm.antennaSelection, RSP2_ANTENNA_OPTIONS)
      if (antennaSelection == null) {
        setErrorMessage('Select a valid RSP2 antenna input.')
        return
      }
      request.antennaSelection = antennaSelection
    }

    hardwareMutation.mutate(request)
  }

  return (
    <div className="rounded-2xl border border-gray-800 bg-gray-900 p-4 space-y-4">
      <div className="flex flex-col gap-3 xl:flex-row xl:items-start xl:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-base font-semibold text-white truncate">{tuner.name || tuner.type}</h2>
            <span className={`rounded-full px-2 py-1 text-[11px] font-semibold ${statusColor} bg-gray-950`}>
              {tuner.status}
            </span>
            <span className={`rounded-full px-2 py-1 text-[11px] ${tuner.enabled ? 'bg-emerald-950 text-emerald-300' : 'bg-gray-800 text-gray-400'}`}>
              {tuner.enabled ? 'Enabled' : 'Disabled'}
            </span>
          </div>
          <p className="mt-1 text-xs text-gray-500">{tuner.type}</p>
        </div>

        <div className="flex flex-wrap gap-2 xl:justify-end">
          <Link
            to={buildSpectrumPath(tuner.id)}
            className="px-3 py-1.5 rounded bg-cyan-900 text-cyan-100 text-sm hover:bg-cyan-800 transition-colors"
          >
            View Spectrum
          </Link>
          <button
            onClick={toggleControls}
            className="px-3 py-1.5 rounded bg-gray-800 text-white text-sm hover:bg-gray-700 transition-colors"
          >
            {showControls ? 'Hide Controls' : 'Show Controls'}
          </button>
          <button
            onClick={() => enabledMutation.mutate(!tuner.enabled)}
            disabled={!canMutate || enabledMutation.isPending || frequencyMutation.isPending || hardwareMutation.isPending}
            className="px-3 py-1.5 rounded bg-blue-700 text-white text-sm hover:bg-blue-600 disabled:opacity-50 transition-colors"
          >
            {enabledMutation.isPending ? 'Updating…' : tuner.enabled ? 'Disable' : 'Enable'}
          </button>
          {isRecordingTuner && (
            <button
              onClick={() => removeRecordingMutation.mutate()}
              disabled={removeRecordingMutation.isPending}
              className="px-3 py-1.5 rounded bg-red-800 text-white text-sm hover:bg-red-700 disabled:opacity-50 transition-colors"
            >
              {removeRecordingMutation.isPending ? 'Removing…' : 'Remove'}
            </button>
          )}
        </div>
      </div>

      <div className="grid gap-3 text-sm sm:grid-cols-2 xl:grid-cols-4">
        <SummaryItem label="Center Frequency">
          <span className="text-gray-200">{formatFrequencyMhz(tuner.centerFrequencyHz)} MHz</span>
        </SummaryItem>
        <SummaryItem label="Sample Rate">
          <span className="text-gray-200">{formatFrequencyMhz(tuner.sampleRate, 2)} MHz</span>
        </SummaryItem>
        {tuner.frequencyCorrection != null && (
          <SummaryItem label="Frequency Correction">
            <span className="text-gray-200">{tuner.frequencyCorrection.toFixed(2)} ppm</span>
          </SummaryItem>
        )}
        {tuner.recordingPath && (
          <SummaryItem label="Recording Source">
            <span className="break-all font-mono text-xs text-gray-300">{tuner.recordingPath}</span>
          </SummaryItem>
        )}
      </div>

      {errorMessage && <p className="text-sm text-red-400">{errorMessage}</p>}

      {showControls && (
        <div className="rounded-xl border border-gray-700 bg-gray-950/80 p-4 space-y-4">
          <div className="space-y-3">
            <div>
              <h3 className="text-sm font-semibold text-white">Retune</h3>
              <p className="text-xs text-gray-500">Adjust the tuner center frequency without leaving the control surface.</p>
            </div>
            <div className="grid gap-3 md:grid-cols-[minmax(0,1fr)_auto] md:items-end">
              <Field id={`${fieldIdPrefix}-center-frequency`} label="Center Frequency (MHz)">
                <input
                  id={`${fieldIdPrefix}-center-frequency`}
                  value={frequencyInput}
                  onChange={(event) => {
                    setFrequencyInput(event.target.value)
                    setIsDirty(true)
                  }}
                  placeholder="851.012500"
                  inputMode="decimal"
                  className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
                />
              </Field>
              <button
                onClick={handleFrequencySave}
                disabled={!canMutate || frequencyMutation.isPending || enabledMutation.isPending || hardwareMutation.isPending}
                className="px-4 py-2 rounded bg-blue-700 text-white text-sm hover:bg-blue-600 disabled:opacity-50 transition-colors"
              >
                {frequencyMutation.isPending ? 'Saving…' : 'Save Frequency'}
              </button>
            </div>
          </div>

          <div className="space-y-3 border-t border-gray-800 pt-4">
            <div>
              <h3 className="text-sm font-semibold text-white">Device Controls</h3>
              <p className="text-xs text-gray-500">Only controls supported by this tuner type are shown.</p>
            </div>

            {hasAdvancedControls ? (
              <>
                <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-3">
                  {tuner.frequencyCorrection != null && (
                    <Field id={`${fieldIdPrefix}-frequency-correction`} label="Frequency Correction (ppm)">
                      <input
                        id={`${fieldIdPrefix}-frequency-correction`}
                        value={hardwareForm.frequencyCorrection}
                        onChange={(event) => updateHardwareFormField('frequencyCorrection', event.target.value)}
                        inputMode="decimal"
                        className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
                      />
                    </Field>
                  )}

                  {tuner.lnaGain != null && (
                    <Field id={`${fieldIdPrefix}-lna-gain`} label="LNA Gain">
                      <input
                        id={`${fieldIdPrefix}-lna-gain`}
                        value={hardwareForm.lnaGain}
                        onChange={(event) => updateHardwareFormField('lnaGain', event.target.value)}
                        inputMode="numeric"
                        className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
                      />
                    </Field>
                  )}

                  {tuner.ifGain != null && (
                    <Field id={`${fieldIdPrefix}-if-gain`} label="IF Gain">
                      <input
                        id={`${fieldIdPrefix}-if-gain`}
                        value={hardwareForm.ifGain}
                        onChange={(event) => updateHardwareFormField('ifGain', event.target.value)}
                        inputMode="numeric"
                        className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
                      />
                    </Field>
                  )}

                  {tuner.mixerGain != null && (
                    <Field id={`${fieldIdPrefix}-mixer-gain`} label="Mixer Gain">
                      <input
                        id={`${fieldIdPrefix}-mixer-gain`}
                        value={hardwareForm.mixerGain}
                        onChange={(event) => updateHardwareFormField('mixerGain', event.target.value)}
                        inputMode="numeric"
                        className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
                      />
                    </Field>
                  )}

                  {tuner.basebandGainReduction != null && (
                    <Field id={`${fieldIdPrefix}-baseband-gr`} label="Baseband Gain Reduction">
                      <input
                        id={`${fieldIdPrefix}-baseband-gr`}
                        value={hardwareForm.basebandGainReduction}
                        onChange={(event) => updateHardwareFormField('basebandGainReduction', event.target.value)}
                        inputMode="numeric"
                        className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
                      />
                    </Field>
                  )}

                  {tuner.agcMode != null && (
                    <Field id={`${fieldIdPrefix}-agc-mode`} label="AGC Mode">
                      <select
                        id={`${fieldIdPrefix}-agc-mode`}
                        value={hardwareForm.agcMode}
                        onChange={(event) => updateHardwareFormField('agcMode', event.target.value)}
                        className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
                      >
                        {RSP_AGC_OPTIONS.map((option) => (
                          <option key={option} value={option}>{option}</option>
                        ))}
                      </select>
                    </Field>
                  )}

                  {tuner.antennaSelection != null && (
                    <Field id={`${fieldIdPrefix}-antenna-selection`} label="Antenna Input">
                      <select
                        id={`${fieldIdPrefix}-antenna-selection`}
                        value={hardwareForm.antennaSelection}
                        onChange={(event) => updateHardwareFormField('antennaSelection', event.target.value)}
                        className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
                      >
                        {RSP2_ANTENNA_OPTIONS.map((option) => (
                          <option key={option} value={option}>{option}</option>
                        ))}
                      </select>
                    </Field>
                  )}

                  {tuner.biasTEnabled != null && (
                    <CheckboxField
                      id={`${fieldIdPrefix}-bias-t`}
                      label="Bias-T Power"
                      checked={hardwareForm.biasTEnabled}
                      onChange={(checked) => updateHardwareFormField('biasTEnabled', checked)}
                    />
                  )}

                  {tuner.lnaAgc != null && (
                    <CheckboxField
                      id={`${fieldIdPrefix}-lna-agc`}
                      label="LNA AGC"
                      checked={hardwareForm.lnaAgc}
                      onChange={(checked) => updateHardwareFormField('lnaAgc', checked)}
                    />
                  )}

                  {tuner.mixerAgc != null && (
                    <CheckboxField
                      id={`${fieldIdPrefix}-mixer-agc`}
                      label="Mixer AGC"
                      checked={hardwareForm.mixerAgc}
                      onChange={(checked) => updateHardwareFormField('mixerAgc', checked)}
                    />
                  )}
                </div>

                <div className="flex flex-wrap gap-2">
                  <button
                    onClick={handleHardwareSave}
                    disabled={!canMutate || hardwareMutation.isPending || enabledMutation.isPending || frequencyMutation.isPending}
                    className="px-4 py-2 rounded bg-blue-700 text-white text-sm hover:bg-blue-600 disabled:opacity-50 transition-colors"
                  >
                    {hardwareMutation.isPending ? 'Saving Controls…' : 'Save Controls'}
                  </button>
                  <button
                    onClick={() => {
                      setFrequencyInput(toFrequencyInputValue(tuner.centerFrequencyHz))
                      setHardwareForm(createHardwareFormState(tuner))
                      setIsDirty(false)
                      setErrorMessage(null)
                    }}
                    className="px-4 py-2 rounded bg-gray-800 text-white text-sm hover:bg-gray-700 transition-colors"
                  >
                    Reset
                  </button>
                </div>
              </>
            ) : (
              <p className="text-sm text-gray-500">No device-specific controls are exposed for this tuner yet.</p>
            )}
          </div>
        </div>
      )}
      {navigationConfirmOpen && (
        <ConfirmationModal
          title="Discard unsaved changes?"
          description="You have unsaved tuner settings. If you navigate away, your changes will be lost."
          confirmLabel="Discard"
          onConfirm={confirmNavigation}
          onCancel={cancelNavigation}
        />
      )}
    </div>
  )
}

function SummaryItem({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="rounded-lg border border-gray-800 bg-gray-950/60 p-3">
      <div className="text-[11px] uppercase tracking-wide text-gray-500">{label}</div>
      <div className="mt-1 text-sm text-white">{children}</div>
    </div>
  )
}

function Field({
  id,
  label,
  children,
}: {
  id: string
  label: string
  children: ReactElement<{ id?: string }> | ((id: string) => ReactNode)
}) {
  let content: ReactNode

  if (typeof children === 'function') {
    content = children(id)
  } else if (isValidElement<{ id?: string }>(children)) {
    content = children.props.id ? children : cloneElement(children, { id })
  } else {
    content = children
  }

  return (
    <div className="block space-y-1">
      <label htmlFor={id} className="text-xs text-gray-400">{label}</label>
      {content}
    </div>
  )
}

function CheckboxField({
  id,
  label,
  checked,
  onChange,
}: {
  id?: string
  label: string
  checked: boolean
  onChange: (checked: boolean) => void
}) {
  return (
    <div className="flex items-center gap-3 rounded border border-gray-800 bg-gray-900 px-3 py-2 text-sm text-gray-200">
      <input
        id={id}
        type="checkbox"
        checked={checked}
        onChange={(event) => onChange(event.target.checked)}
        className="h-4 w-4 rounded"
      />
      <label htmlFor={id}>{label}</label>
    </div>
  )
}
