import { useState, useEffect, useRef, useMemo, useCallback, Fragment, type ReactNode, type ChangeEvent } from 'react'
import { NavLink, useParams } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { preferencesApi, jmbeApi, systemApi, audioApi, calibrationApi, type JmbeStatusDTO, type CalibrationStatusDTO } from '../api/client'
import { ConfirmationModal } from '../components/common/ConfirmationModal'
import { useDirtyGuard } from '../hooks/useDirtyGuard'
import { useStompSubscription } from '../hooks/useStompSubscription'
import { cloneDirtyValue, serializeDirtyValue } from '../utils/settingsDirty'
import { useNotificationsStore } from '../store/notificationsStore'

// ── Section registry ──────────────────────────────────────────────────────────

interface SettingsNavItem {
  key: string
  label: string
}

interface SettingsNavGroup {
  label: string
  items: SettingsNavItem[]
}

interface SelectOption {
  value: string
  label: string
}

interface Mp3SettingOption extends SelectOption {
  supportedAudioSampleRates: string[]
}

const SETTINGS_NAV_GROUPS: SettingsNavGroup[] = [
  {
    label: 'Application',
    items: [{ key: 'application', label: 'Application' }],
  },
  {
    label: 'Audio',
    items: [
      { key: 'calls', label: 'Call Management' },
      { key: 'mp3', label: 'MP3' },
      { key: 'audio', label: 'Output/Tones' },
      { key: 'recording', label: 'Record' },
    ],
  },
  {
    label: 'CPU',
    items: [{ key: 'calibration', label: 'Vector Calibration' }],
  },
  {
    label: 'Decoder',
    items: [{ key: 'jmbe', label: 'JMBE Audio Library' }],
  },
  {
    label: 'Display',
    items: [
      { key: 'display', label: 'Channel Events' },
      { key: 'talkgroups', label: 'Talkgroup & Radio ID' },
    ],
  },
  {
    label: 'File Storage',
    items: [{ key: 'directories', label: 'Directories' }],
  },
  {
    label: 'Source',
    items: [{ key: 'tuners', label: 'Tuners' }],
  },
  {
    label: 'Web Console',
    items: [
      { key: 'web', label: 'Web Server' },
      { key: 'notifications', label: 'Notifications' },
    ],
  },
]

const SETTINGS_ITEMS = SETTINGS_NAV_GROUPS.flatMap(group => group.items)

const PATCH_GROUP_STREAMING_OPTIONS = [
  { value: 'PATCH_GROUP', label: 'Patch Group' },
  { value: 'TALKGROUPS', label: 'Individual Talkgroups' },
] as const

const TONE_FREQUENCY_OPTIONS = [
  'F300', 'F400', 'F500', 'F600', 'F700', 'F800', 'F900', 'F1000', 'F1100', 'F1200', 'F1300',
  'F1400', 'F1500', 'F1600', 'F1700', 'F1800', 'F1900', 'F2000', 'F2100', 'F2200', 'F2300', 'F2400', 'F2500',
] as const

const TONE_VOLUME_OPTIONS = ['V1', 'V2', 'V3', 'V4', 'V5', 'V6', 'V7', 'V8', 'V9', 'V10'] as const

const DEFAULT_MP3_SETTING_OPTIONS: Mp3SettingOption[] = [
  { value: 'CBR_16', label: 'CBR - Constant Bit Rate 16 kbps (default)', supportedAudioSampleRates: ['SR_8000', 'SR_32_8000', 'SR_16000', 'SR_32_16000'] },
  { value: 'CBR_32', label: 'CBR - Constant Bit Rate 32 kbps', supportedAudioSampleRates: ['SR_8000', 'SR_32_8000', 'SR_16000', 'SR_32_16000', 'SR_22050', 'SR_32_22050'] },
  { value: 'ABR_56', label: 'ABR - Average Bit Rate 56 kbps', supportedAudioSampleRates: ['SR_8000', 'SR_16000', 'SR_22050', 'SR_44100', 'SR_32_8000', 'SR_32_16000', 'SR_32_22050', 'SR_32_44100'] },
  { value: 'VBR_5', label: 'VBR - Variable Bit Rate - Better Quality', supportedAudioSampleRates: ['SR_8000', 'SR_16000', 'SR_22050', 'SR_44100', 'SR_32_8000', 'SR_32_16000', 'SR_32_22050', 'SR_32_44100'] },
  { value: 'VBR_7', label: 'VBR - Variable Bit Rate - Good Quality', supportedAudioSampleRates: ['SR_8000', 'SR_32_8000', 'SR_16000', 'SR_32_16000', 'SR_22050', 'SR_32_22050'] },
]

const DEFAULT_AUDIO_SAMPLE_RATE_OPTIONS: SelectOption[] = [
  { value: 'SR_8000', label: '16-Bit 8000 Hz (no resample)' },
  { value: 'SR_16000', label: '16-Bit 16000 Hz (default)' },
  { value: 'SR_22050', label: '16-Bit 22050 Hz' },
  { value: 'SR_44100', label: '16-Bit 44100 Hz' },
  { value: 'SR_32_8000', label: '32-Bit 8000 Hz (no resample)' },
  { value: 'SR_32_16000', label: '32-Bit 16000 Hz' },
  { value: 'SR_32_22050', label: '32-Bit 22050 Hz' },
  { value: 'SR_32_44100', label: '32-Bit 44100 Hz' },
]

const CHANNELIZER_OPTIONS: SelectOption[] = [
  { value: 'POLYPHASE', label: 'Polyphase' },
  { value: 'HETERODYNE', label: 'Heterodyne' },
]

const RSP_DUO_SELECTION_OPTIONS: SelectOption[] = [
  { value: 'DUAL', label: 'Dual Tuner' },
  { value: 'SINGLE_1', label: 'Single Tuner 1' },
  { value: 'SINGLE_2', label: 'Single Tuner 2' },
]

function formatToneFrequencyLabel(value: string) {
  return value.replace(/^F/, '')
}

function formatToneVolumeLabel(value: string) {
  return value.replace(/^V/, '')
}

// ── Layout ────────────────────────────────────────────────────────────────────

export function Settings() {
  const { section } = useParams<{ section?: string }>()
  const active = SETTINGS_ITEMS.some(item => item.key === section) ? section! : null
  const [sectionDirty, setSectionDirty] = useState(false)
  const { navigationConfirmOpen, confirmNavigation, cancelNavigation } = useDirtyGuard(sectionDirty)

  return (
    <div className="rounded-xl border border-gray-800 bg-gray-900 overflow-hidden">
      <div className="border-b border-gray-800 px-5 py-4">
        <h1 className="text-lg font-semibold text-white">User Preferences</h1>
        <p className="mt-1 text-sm text-gray-400">
          Desktop-aligned preference groups for application, audio, display, storage, source, and web-console behavior.
        </p>
      </div>

      <div className="grid min-h-190 lg:grid-cols-[248px_minmax(0,1fr)]">
        <aside className="border-r border-gray-800 bg-gray-950/70 p-3">
          <nav className="space-y-2">
            {SETTINGS_NAV_GROUPS.map(group => (
              <div key={group.label} className="space-y-1">
                <div className="flex items-center gap-2 px-2 py-1 text-sm font-medium text-gray-300">
                  <span className="text-xs text-gray-500">▾</span>
                  <span>{group.label}</span>
                </div>
                <div className="ml-6 space-y-0.5 border-l border-gray-800 pl-3">
                  {group.items.map(item => (
                    <NavLink
                      key={item.key}
                      to={`/settings/${item.key}`}
                      className={({ isActive }) =>
                        `block rounded px-3 py-1.5 text-sm transition-colors ` +
                        (isActive || active === item.key
                          ? 'bg-blue-600 text-white'
                          : 'text-gray-400 hover:bg-gray-800 hover:text-white')
                      }
                    >
                      {item.label}
                    </NavLink>
                  ))}
                </div>
              </div>
            ))}
          </nav>
        </aside>

        <div className="min-w-0 bg-gray-950/20 px-6 py-6">
          {active === null && <SettingsPlaceholder />}
          {active === 'application' && <ApplicationSection onDirtyChange={setSectionDirty} />}
          {active === 'web'         && <WebSection onDirtyChange={setSectionDirty} />}
          {active === 'directories' && <DirectoriesSection onDirtyChange={setSectionDirty} />}
          {active === 'display'     && <DisplaySection onDirtyChange={setSectionDirty} />}
          {active === 'calls'       && <CallsSection onDirtyChange={setSectionDirty} />}
          {active === 'recording'   && <RecordingSection onDirtyChange={setSectionDirty} />}
          {active === 'mp3'         && <Mp3Section onDirtyChange={setSectionDirty} />}
          {active === 'tuners'      && <TunersSection onDirtyChange={setSectionDirty} />}
          {active === 'audio'       && <AudioSection onDirtyChange={setSectionDirty} />}
          {active === 'talkgroups'  && <TalkgroupsSection onDirtyChange={setSectionDirty} />}
          {active === 'jmbe'        && <JmbeSection onDirtyChange={setSectionDirty} />}
          {active === 'calibration'   && <CalibrationSection />}
          {active === 'notifications' && <NotificationsSection />}
        </div>
      </div>

      {navigationConfirmOpen && (
        <ConfirmationModal
          title="Discard unsaved settings changes?"
          description="You have unsaved settings changes. If you navigate away, those changes will be lost."
          confirmLabel="Discard"
          onConfirm={confirmNavigation}
          onCancel={cancelNavigation}
        />
      )}
    </div>
  )
}

function SettingsPlaceholder() {
  return (
    <div className="flex min-h-135 items-start rounded-lg border border-dashed border-gray-800 bg-gray-950/40 px-6 py-6">
      <p className="text-sm text-gray-400">Please select a preference ...</p>
    </div>
  )
}

// ── Shared hook ───────────────────────────────────────────────────────────────

function usePrefSection(category: string) {
  const queryClient = useQueryClient()
  const { data, isLoading, error } = useQuery({
    queryKey: ['preferences', category],
    queryFn:  () => preferencesApi.get(category),
  })
  const mutation = useMutation({
    mutationFn: (updates: Record<string, unknown>) => preferencesApi.update(category, updates),
    onSuccess:  () => queryClient.invalidateQueries({ queryKey: ['preferences', category] }),
  })
  return { data, isLoading, error, mutation }
}

function extractErrorMessage(e: unknown, fallback = 'An error occurred.'): string {
  return (
    (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
  )
}

function useSaveState() {
  const [saveError, setSaveError] = useState<string | null>(null)
  const [saved, setSaved]         = useState(false)
  const timerRef = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)

  useEffect(() => {
    return () => { if (timerRef.current !== undefined) clearTimeout(timerRef.current) }
  }, [])

  function onSuccess() {
    setSaved(true)
    if (timerRef.current !== undefined) clearTimeout(timerRef.current)
    timerRef.current = setTimeout(() => setSaved(false), 3_000)
  }
  function onError(e: unknown) {
    setSaveError(extractErrorMessage(e, 'Save failed.'))
  }
  function reset() {
    if (timerRef.current !== undefined) clearTimeout(timerRef.current)
    timerRef.current = undefined
    setSaveError(null)
    setSaved(false)
  }

  return { saveError, saved, onSuccess, onError, reset }
}

type DirtyChangeHandler = (dirty: boolean) => void

interface DirtyAwareSectionProps {
  onDirtyChange: DirtyChangeHandler
}

function useSectionDirtyState(currentValue: unknown, onDirtyChange: DirtyChangeHandler) {
  const savedValueRef = useRef<string | null>(null)
  const serializedCurrent = useMemo(() => serializeDirtyValue(currentValue), [currentValue])

  const syncSaved = useCallback((value: unknown) => {
    savedValueRef.current = serializeDirtyValue(value)
    onDirtyChange(false)
  }, [onDirtyChange])

  const isDirty = savedValueRef.current !== null && serializedCurrent !== null && serializedCurrent !== savedValueRef.current

  useEffect(() => {
    onDirtyChange(isDirty)

    return () => {
      onDirtyChange(false)
    }
  }, [isDirty, onDirtyChange])

  return { syncSaved }
}

// ── Shared presentational components ─────────────────────────────────────────

const inputClass =
  'w-full bg-gray-800 border border-gray-700 rounded px-2 py-1.5 text-white text-sm focus:outline-none focus:border-blue-500'
const selectClass =
  'w-full bg-gray-800 border border-gray-700 rounded px-2 py-1.5 text-white text-sm focus:outline-none focus:border-blue-500'
const secondaryButtonClass =
  'px-3 py-1.5 text-sm bg-gray-700 hover:bg-gray-600 disabled:opacity-50 disabled:cursor-not-allowed text-white rounded-md transition-colors'

function Card({ children }: { children: ReactNode }) {
  return (
    <div className="bg-gray-900 border border-gray-800 rounded-lg p-5 space-y-4">
      {children}
    </div>
  )
}

function Field({ label, children, hint }: { label: string; children: ReactNode; hint?: string }) {
  return (
    <div>
      <label className="block text-xs text-gray-400 mb-1">{label}</label>
      {children}
      {hint && <p className="text-xs text-gray-600 mt-1">{hint}</p>}
    </div>
  )
}

function CheckboxField({
  label, checked, onChange, hint, disabled = false,
}: { label: string; checked: boolean; onChange: (v: boolean) => void; hint?: string; disabled?: boolean }) {
  return (
    <label className={`flex items-start gap-3 ${disabled ? 'cursor-not-allowed opacity-70' : 'cursor-pointer'}`}>
      <input
        type="checkbox"
        checked={checked}
        disabled={disabled}
        onChange={e => onChange(e.target.checked)}
        className="mt-0.5 w-4 h-4 rounded border-gray-600 bg-gray-800 text-blue-500 focus:ring-0"
      />
      <span className="flex-1">
        <span className="block text-sm text-gray-300">{label}</span>
        {hint && <span className="block text-xs text-gray-600 mt-0.5">{hint}</span>}
      </span>
    </label>
  )
}

function FeedbackRow({ error, saved }: { error: string | null; saved: boolean }) {
  if (error) return <p className="text-red-400 text-sm">{error}</p>
  if (saved)  return <p className="text-green-400 text-sm">Saved successfully.</p>
  return null
}

function SaveBtn({ isPending, onClick }: { isPending: boolean; onClick: () => void }) {
  return (
    <button
      onClick={onClick}
      disabled={isPending}
      className="px-4 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded disabled:opacity-50 disabled:cursor-not-allowed"
    >
      {isPending ? 'Saving…' : 'Save Changes'}
    </button>
  )
}

// ── Application section ───────────────────────────────────────────────────────

interface AppForm {
  channelAutoStartTimeout: number
  automaticDiagnosticMonitoring: boolean
}

function ApplicationSection({ onDirtyChange }: DirtyAwareSectionProps) {
  const { data, isLoading, error, mutation } = usePrefSection('application')
  const [form, setForm] = useState<AppForm | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const { syncSaved } = useSectionDirtyState(form, onDirtyChange)

  useEffect(() => {
    if (data) {
      const initialForm: AppForm = {
        channelAutoStartTimeout:       (data.channelAutoStartTimeout as number)  ?? 0,
        automaticDiagnosticMonitoring: (data.automaticDiagnosticMonitoring as boolean) ?? false,
      }
      setForm(initialForm)
      syncSaved(initialForm)
    }
  }, [data, syncSaved])

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>
  if (!form)     return null

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Application</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <p className="text-sm text-gray-200">Application Health and Diagnostic Monitoring.</p>
        <CheckboxField
          label="Enable Diagnostic Monitoring"
          hint="Periodically collect CPU, memory, and thread diagnostics."
          checked={form.automaticDiagnosticMonitoring}
          onChange={v => setForm(f => f && { ...f, automaticDiagnosticMonitoring: v })}
        />
      </Card>
      <Card>
        <Field label="Channel Auto-Start Timeout" hint="Set to 0 to disable.">
          <div className="flex items-center gap-3">
            <input
              type="number" min={0} value={form.channelAutoStartTimeout}
              onChange={e => setForm(f => f && { ...f, channelAutoStartTimeout: parseInt(e.target.value, 10) || 0 })}
              className={`${inputClass} max-w-32`}
            />
            <span className="text-sm text-gray-400">seconds</span>
          </div>
        </Field>
      </Card>
      <SaveBtn
        isPending={mutation.isPending}
        onClick={() => {
          const nextForm = cloneDirtyValue(form)
          reset()
          mutation.mutate(nextForm as unknown as Record<string, unknown>, {
            onSuccess: () => {
              syncSaved(nextForm)
              onSuccess()
            },
            onError,
          })
        }}
      />
    </div>
  )
}

// ── Web Server section ────────────────────────────────────────────────────────

interface WebForm {
  enabled: boolean
  port: number | ''
  bindAddress: string
  authEnabled: boolean
  username: string
  httpsEnabled: boolean
  keystorePath: string
  mutationRateLimitRps: number | ''
  eventBatchMs: number | ''
}

function WebSection({ onDirtyChange }: DirtyAwareSectionProps) {
  const { data, isLoading, error, mutation } = usePrefSection('web')
  const [form, setForm] = useState<WebForm | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const { syncSaved } = useSectionDirtyState(form, onDirtyChange)

  useEffect(() => {
    if (data) {
      const initialForm: WebForm = {
        enabled:              (data.enabled as boolean)       ?? true,
        port:                 (data.port as number)           ?? 8080,
        bindAddress:          (data.bindAddress as string)    ?? '',
        authEnabled:          (data.authEnabled as boolean)   ?? false,
        username:             (data.username as string)       ?? '',
        httpsEnabled:         (data.httpsEnabled as boolean)  ?? false,
        keystorePath:         (data.keystorePath as string)   ?? '',
        mutationRateLimitRps: (data.mutationRateLimitRps as number) ?? 10,
        eventBatchMs:         (data.eventBatchMs as number)   ?? 1000,
      }
      setForm(initialForm)
      syncSaved(initialForm)
    }
  }, [data, syncSaved])

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>
  if (!form)     return null

  const str  = (key: keyof WebForm) => (e: ChangeEvent<HTMLInputElement>) =>
    setForm(f => f && { ...f, [key]: e.target.value })
  const num  = (key: keyof WebForm) => (e: ChangeEvent<HTMLInputElement>) => {
    if (e.target.value === '') {
      setForm(f => f && { ...f, [key]: '' })
    } else {
      const parsed = parseInt(e.target.value, 10)
      if (!Number.isNaN(parsed)) setForm(f => f && { ...f, [key]: parsed })
    }
  }
  const bool = (key: keyof WebForm) => (v: boolean) =>
    setForm(f => f && { ...f, [key]: v })

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Web Server</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <p className="text-xs text-gray-500 uppercase tracking-wide">Connection</p>
        <CheckboxField label="Enable Web Server" checked={form.enabled} onChange={bool('enabled')} />
        <Field label="Port" hint="1–65535">
          <input type="number" min={1} max={65535} value={form.port} onChange={num('port')} className={inputClass} />
        </Field>
        <Field label="Bind Address" hint="Use a literal IPv4 or IPv6 address such as 127.0.0.1 or 0.0.0.0.">
          <input type="text" value={form.bindAddress} onChange={str('bindAddress')} placeholder="127.0.0.1 or 0.0.0.0" className={inputClass} />
        </Field>
      </Card>
      <Card>
        <p className="text-xs text-gray-500 uppercase tracking-wide">Authentication</p>
        <CheckboxField label="Require Authentication" checked={form.authEnabled} onChange={bool('authEnabled')} />
        <Field label="Username" hint="Read from SDRTRUNK_WEB_USERNAME. Set SDRTRUNK_WEB_USERNAME and SDRTRUNK_WEB_PASSWORD before starting the app.">
          <input
            type="text"
            value={form.username}
            readOnly
            placeholder="Configured from SDRTRUNK_WEB_USERNAME"
            className={`${inputClass} read-only:cursor-not-allowed read-only:opacity-70`}
          />
        </Field>
      </Card>
      <Card>
        <p className="text-xs text-gray-500 uppercase tracking-wide">TLS</p>
        <CheckboxField label="Enable HTTPS" checked={form.httpsEnabled} onChange={bool('httpsEnabled')} />
        <Field label="Keystore Path">
          <input type="text" value={form.keystorePath} onChange={str('keystorePath')} className={inputClass} />
        </Field>
      </Card>
      <Card>
        <p className="text-xs text-gray-500 uppercase tracking-wide">Tuning</p>
        <Field label="Mutation Rate Limit (requests/second)">
          <input type="number" min={1} value={form.mutationRateLimitRps} onChange={num('mutationRateLimitRps')} className={inputClass} />
        </Field>
        <Field label="Event Batch Window (ms)">
          <input type="number" min={0} value={form.eventBatchMs} onChange={num('eventBatchMs')} className={inputClass} />
        </Field>
      </Card>
      <SaveBtn
        isPending={mutation.isPending}
        onClick={() => {
          const nextForm: WebForm = {
            ...cloneDirtyValue(form),
            port: form.port === '' ? 8080 : form.port,
            mutationRateLimitRps: form.mutationRateLimitRps === '' ? 10 : form.mutationRateLimitRps,
            eventBatchMs: form.eventBatchMs === '' ? 1000 : form.eventBatchMs,
          }
          const { username: _username, ...payload } = nextForm
          reset()
          mutation.mutate(payload as Record<string, unknown>, {
            onSuccess: () => {
              syncSaved(nextForm)
              onSuccess()
            },
            onError,
          })
        }}
      />
    </div>
  )
}

// ── Directories section ───────────────────────────────────────────────────────

interface DirsForm {
  applicationRoot: string
  applicationLogs: string
  configuration: string
  recordings: string
  eventLogs: string
  jmbeLibraries: string
  screenCaptures: string
  playlists: string
  streaming: string
  maxUsageEventLogsMb: number
  maxUsageRecordingsMb: number
}

type DirsPathFieldKey = Exclude<keyof DirsForm, 'maxUsageEventLogsMb' | 'maxUsageRecordingsMb'>

const DIR_FIELDS: { key: DirsPathFieldKey; label: string }[] = [
  { key: 'applicationRoot', label: 'Application Root' },
  { key: 'applicationLogs', label: 'Application Logs' },
  { key: 'configuration',   label: 'Configuration' },
  { key: 'recordings',      label: 'Recordings' },
  { key: 'eventLogs',       label: 'Event Logs' },
  { key: 'jmbeLibraries',   label: 'JMBE Libraries' },
  { key: 'screenCaptures',  label: 'Screen Captures' },
  { key: 'playlists',       label: 'Playlists' },
  { key: 'streaming',       label: 'Streaming' },
]

function DirectoriesSection({ onDirtyChange }: DirtyAwareSectionProps) {
  const { data, isLoading, error, mutation } = usePrefSection('directories')
  const { data: sysPaths } = useQuery({
    queryKey: ['system', 'paths'],
    queryFn:  systemApi.getPaths,
    staleTime: 60_000,
  })
  const [form, setForm] = useState<DirsForm | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const { syncSaved } = useSectionDirtyState(form, onDirtyChange)

  useEffect(() => {
    if (data) {
      const initialForm: DirsForm = {
        applicationRoot: (data.applicationRoot as string) ?? '',
        applicationLogs: (data.applicationLogs as string) ?? '',
        configuration:   (data.configuration as string)   ?? '',
        recordings:      (data.recordings as string)      ?? '',
        eventLogs:       (data.eventLogs as string)       ?? '',
        jmbeLibraries:   (data.jmbeLibraries as string)   ?? '',
        screenCaptures:  (data.screenCaptures as string)  ?? '',
        playlists:       (data.playlists as string)       ?? '',
        streaming:       (data.streaming as string)       ?? '',
        maxUsageEventLogsMb:  (data.maxUsageEventLogsMb as number)  ?? 200,
        maxUsageRecordingsMb: (data.maxUsageRecordingsMb as number) ?? 2000,
      }
      setForm(initialForm)
      syncSaved(initialForm)
    }
  }, [data, syncSaved])

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>
  if (!form)     return null

  const str = (key: keyof DirsForm) => (e: ChangeEvent<HTMLInputElement>) =>
    setForm(f => f && { ...f, [key]: e.target.value })
  const num = (key: 'maxUsageEventLogsMb' | 'maxUsageRecordingsMb') => (e: ChangeEvent<HTMLInputElement>) =>
    setForm(f => f && { ...f, [key]: parseInt(e.target.value, 10) || 0 })

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Directories</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <div className="grid grid-cols-[180px_minmax(0,1fr)] gap-x-4 gap-y-3">
          <div className="text-xs uppercase tracking-wide text-gray-500">Item</div>
          <div className="text-xs uppercase tracking-wide text-gray-500">Directory</div>
          {DIR_FIELDS.map(({ key, label }) => (
            <Fragment key={key}>
              <div className="text-sm text-gray-300">{label}</div>
              <input type="text" value={form[key]} onChange={str(key)} className={inputClass} />
            </Fragment>
          ))}
        </div>
      </Card>
      <Card>
        <h2 className="text-sm font-semibold text-gray-200">File storage usage monitoring - maximum size thresholds (MB)</h2>
        <div className="grid gap-4 md:grid-cols-2">
          <Field label="Event Logs">
            <input type="number" min={0} value={form.maxUsageEventLogsMb} onChange={num('maxUsageEventLogsMb')} className={inputClass} />
          </Field>
          <Field label="Recordings">
            <input type="number" min={0} value={form.maxUsageRecordingsMb} onChange={num('maxUsageRecordingsMb')} className={inputClass} />
          </Field>
        </div>
      </Card>
      <SaveBtn
        isPending={mutation.isPending}
        onClick={() => {
          const nextForm = cloneDirtyValue(form)
          reset()
          mutation.mutate(nextForm as unknown as Record<string, unknown>, {
            onSuccess: () => {
              syncSaved(nextForm)
              onSuccess()
            },
            onError,
          })
        }}
      />
      {sysPaths && (
        <details className="text-xs text-gray-500">
          <summary className="cursor-pointer hover:text-gray-400 select-none">
            System paths (effective)
          </summary>
          <div className="mt-2 bg-gray-900 border border-gray-800 rounded p-3 space-y-1 font-mono">
            {Object.entries(sysPaths).map(([k, v]) => (
              <div key={k}>
                <span className="text-gray-400">{k}: </span>
                <span className="text-gray-300">{String(v)}</span>
              </div>
            ))}
          </div>
        </details>
      )}
    </div>
  )
}

// ── Display section ───────────────────────────────────────────────────────────

const TIMESTAMP_FORMATS = [
  'TIMESTAMP_DEFAULT', 'TIMESTAMP_COLONS', 'TIMESTAMP_MILLIS', 'TIMESTAMP_COMPACT',
  'DATE_DASHES', 'DATE_COLONS', 'DATE_COMPACT',
  'TIME_COMPACT', 'TIME_COLONS', 'TIME_MILLIS', 'TIME_SECONDS',
]

function DisplaySection({ onDirtyChange }: DirtyAwareSectionProps) {
  const { data, isLoading, error, mutation } = usePrefSection('display')
  const [timestampFormat, setTimestampFormat] = useState('TIMESTAMP_DEFAULT')
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const { syncSaved } = useSectionDirtyState(timestampFormat, onDirtyChange)

  useEffect(() => {
    if (data) {
      const initialValue = (data.timestampFormat as string) ?? 'TIMESTAMP_DEFAULT'
      setTimestampFormat(initialValue)
      syncSaved(initialValue)
    }
  }, [data, syncSaved])

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Channel Events</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <Field label="Timestamp Format">
          <select
            value={timestampFormat}
            onChange={e => setTimestampFormat(e.target.value)}
            className={selectClass}
          >
            {TIMESTAMP_FORMATS.map(v => <option key={v} value={v}>{v}</option>)}
          </select>
        </Field>
      </Card>
      <SaveBtn
        isPending={mutation.isPending}
        onClick={() => {
          const nextValue = cloneDirtyValue(timestampFormat)
          reset()
          mutation.mutate({ timestampFormat: nextValue }, {
            onSuccess: () => {
              syncSaved(nextValue)
              onSuccess()
            },
            onError,
          })
        }}
      />
    </div>
  )
}

// ── Calls section ─────────────────────────────────────────────────────────────

interface CallsForm {
  duplicateCallDetectionByTalkgroupEnabled: boolean
  duplicateCallDetectionByRadioEnabled: boolean
  duplicatePlaybackSuppressionEnabled: boolean
  duplicateRecordingSuppressionEnabled: boolean
  duplicateStreamingSuppressionEnabled: boolean
  patchGroupStreamingOption: string
}

function CallsSection({ onDirtyChange }: DirtyAwareSectionProps) {
  const { data, isLoading, error, mutation } = usePrefSection('calls')
  const [form, setForm] = useState<CallsForm | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const { syncSaved } = useSectionDirtyState(form, onDirtyChange)

  useEffect(() => {
    if (data) {
      const initialForm: CallsForm = {
        duplicateCallDetectionByTalkgroupEnabled: (data.duplicateCallDetectionByTalkgroupEnabled as boolean) ?? false,
        duplicateCallDetectionByRadioEnabled:     (data.duplicateCallDetectionByRadioEnabled as boolean)     ?? false,
        duplicatePlaybackSuppressionEnabled:      (data.duplicatePlaybackSuppressionEnabled as boolean)      ?? false,
        duplicateRecordingSuppressionEnabled:     (data.duplicateRecordingSuppressionEnabled as boolean)     ?? false,
        duplicateStreamingSuppressionEnabled:     (data.duplicateStreamingSuppressionEnabled as boolean)     ?? false,
        patchGroupStreamingOption:                (data.patchGroupStreamingOption as string)                ?? 'PATCH_GROUP',
      }
      setForm(initialForm)
      syncSaved(initialForm)
    }
  }, [data, syncSaved])

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>
  if (!form)     return null

  const tog = (key: keyof CallsForm) => (v: boolean) => setForm(f => f && { ...f, [key]: v })

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Call Management</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <div className="space-y-2">
          <p className="text-sm text-gray-200">Duplicate Call Detection</p>
          <p className="text-xs text-gray-500">
            Detect duplicate calls across channels that share a common System name in each channel configuration.
          </p>
        </div>
        <CheckboxField
          label="Talkgroup. Detect duplicate calls by matching talkgroup or patchgroup values"
          checked={form.duplicateCallDetectionByTalkgroupEnabled}
          onChange={tog('duplicateCallDetectionByTalkgroupEnabled')}
        />
        <CheckboxField
          label="Radio ID. Detect duplicate calls by matching radio identifiers."
          checked={form.duplicateCallDetectionByRadioEnabled}
          onChange={tog('duplicateCallDetectionByRadioEnabled')}
        />
        <p className="text-xs text-gray-500">
          Note: be careful when enabling duplicate call detection by Radio ID because this can produce unintended
          side-effects when the same radio appears across simultaneous talkgroup activity.
        </p>
      </Card>
      <Card>
        <div className="space-y-2">
          <p className="text-sm text-gray-200">Duplicate Call Suppression</p>
          <p className="text-xs text-gray-500">When duplicate call audio is detected, suppress the audio during:</p>
        </div>
        <CheckboxField
          label="Listening"
          checked={form.duplicatePlaybackSuppressionEnabled}
          onChange={tog('duplicatePlaybackSuppressionEnabled')}
        />
        <CheckboxField
          label="Recording"
          checked={form.duplicateRecordingSuppressionEnabled}
          onChange={tog('duplicateRecordingSuppressionEnabled')}
        />
        <CheckboxField
          label="Streaming"
          checked={form.duplicateStreamingSuppressionEnabled}
          onChange={tog('duplicateStreamingSuppressionEnabled')}
        />
      </Card>
      <Card>
        <Field label="Patch Group Streaming">
          <select
            value={form.patchGroupStreamingOption}
            onChange={e => setForm(f => f && { ...f, patchGroupStreamingOption: e.target.value })}
            className={selectClass}
          >
            {PATCH_GROUP_STREAMING_OPTIONS.map(option => (
              <option key={option.value} value={option.value}>{option.label}</option>
            ))}
          </select>
        </Field>
      </Card>
      <SaveBtn
        isPending={mutation.isPending}
        onClick={() => {
          const nextForm = cloneDirtyValue(form)
          reset()
          mutation.mutate(nextForm as unknown as Record<string, unknown>, {
            onSuccess: () => {
              syncSaved(nextForm)
              onSuccess()
            },
            onError,
          })
        }}
      />
    </div>
  )
}

// ── Recording section ─────────────────────────────────────────────────────────

function RecordingSection({ onDirtyChange }: DirtyAwareSectionProps) {
  const { data, isLoading, error, mutation } = usePrefSection('recording')
  const [audioRecordFormat, setAudioRecordFormat] = useState('WAVE')
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const { syncSaved } = useSectionDirtyState(audioRecordFormat, onDirtyChange)

  useEffect(() => {
    if (data) {
      const initialValue = (data.audioRecordFormat as string) ?? 'WAVE'
      setAudioRecordFormat(initialValue)
      syncSaved(initialValue)
    }
  }, [data, syncSaved])

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Record</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <Field label="Audio Record Format">
          <select
            value={audioRecordFormat}
            onChange={e => setAudioRecordFormat(e.target.value)}
            className={selectClass}
          >
            <option value="WAVE">WAVE</option>
            <option value="MP3">MP3</option>
          </select>
        </Field>
      </Card>
      <SaveBtn
        isPending={mutation.isPending}
        onClick={() => {
          const nextValue = cloneDirtyValue(audioRecordFormat)
          reset()
          mutation.mutate({ audioRecordFormat: nextValue }, {
            onSuccess: () => {
              syncSaved(nextValue)
              onSuccess()
            },
            onError,
          })
        }}
      />
    </div>
  )
}

// ── MP3 section ───────────────────────────────────────────────────────────────

function Mp3Section({ onDirtyChange }: DirtyAwareSectionProps) {
  const { data, isLoading, error, mutation } = usePrefSection('mp3')
  const [form, setForm] = useState<{ mp3Setting: string; audioSampleRate: string; normalizeAudioBeforeEncode: boolean } | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const { syncSaved } = useSectionDirtyState(form, onDirtyChange)

  const settingOptions = (data?.availableMp3Settings as Mp3SettingOption[] | undefined) ?? DEFAULT_MP3_SETTING_OPTIONS
  const sampleRateOptions = (data?.availableAudioSampleRates as SelectOption[] | undefined) ?? DEFAULT_AUDIO_SAMPLE_RATE_OPTIONS

  useEffect(() => {
    if (data) {
      const initialForm = {
        mp3Setting:                 (data.mp3Setting as string)                 ?? 'CBR_16',
        audioSampleRate:            (data.audioSampleRate as string)            ?? 'SR_16000',
        normalizeAudioBeforeEncode: (data.normalizeAudioBeforeEncode as boolean) ?? false,
      }
      setForm(initialForm)
      syncSaved(initialForm)
    }
  }, [data, syncSaved])

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>
  if (!form)     return null

  const selectedSetting = settingOptions.find(option => option.value === form.mp3Setting) ?? settingOptions[0]
  const supportedSampleRates = new Set(selectedSetting?.supportedAudioSampleRates ?? sampleRateOptions.map(option => option.value))
  const visibleSampleRateOptions = sampleRateOptions.filter(option => supportedSampleRates.has(option.value))

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">MP3</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <Field label="MP3 Quality Setting">
          <select
            value={form.mp3Setting}
            onChange={e => {
              const nextSetting = settingOptions.find(option => option.value === e.target.value)
              const supportedRates = nextSetting?.supportedAudioSampleRates ?? []

              setForm(current => {
                if (!current) return current

                return {
                  ...current,
                  mp3Setting: e.target.value,
                  audioSampleRate: supportedRates.includes(current.audioSampleRate)
                    ? current.audioSampleRate
                    : (supportedRates[0] ?? current.audioSampleRate),
                }
              })
            }}
            className={selectClass}
          >
            {settingOptions.map(option => <option key={option.value} value={option.value}>{option.label}</option>)}
          </select>
        </Field>
        <Field label="Audio Sample Rate">
          <select
            value={form.audioSampleRate}
            onChange={e => setForm(f => f && { ...f, audioSampleRate: e.target.value })}
            className={selectClass}
          >
            {visibleSampleRateOptions.map(option => <option key={option.value} value={option.value}>{option.label}</option>)}
          </select>
        </Field>
        <CheckboxField
          label="Normalize Audio Before Encoding"
          checked={form.normalizeAudioBeforeEncode}
          onChange={value => setForm(current => current && { ...current, normalizeAudioBeforeEncode: value })}
        />
      </Card>
      <SaveBtn
        isPending={mutation.isPending}
        onClick={() => {
          const nextForm = cloneDirtyValue(form)
          reset()
          mutation.mutate(nextForm as unknown as Record<string, unknown>, {
            onSuccess: () => {
              syncSaved(nextForm)
              onSuccess()
            },
            onError,
          })
        }}
      />
    </div>
  )
}

// ── Tuners section ────────────────────────────────────────────────────────────

function TunersSection({ onDirtyChange }: DirtyAwareSectionProps) {
  const { data, isLoading, error, mutation } = usePrefSection('tuners')
  const [form, setForm] = useState<{ channelizerType: string; rspDuoSelectionMode: string } | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const { syncSaved } = useSectionDirtyState(form, onDirtyChange)

  useEffect(() => {
    if (data) {
      const initialForm = {
        channelizerType:     (data.channelizerType as string)     ?? 'POLYPHASE',
        rspDuoSelectionMode: (data.rspDuoSelectionMode as string) ?? 'DUAL',
      }
      setForm(initialForm)
      syncSaved(initialForm)
    }
  }, [data, syncSaved])

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>
  if (!form)     return null

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Tuners</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <Field label="Channelizer Type" hint="POLYPHASE: higher quality. HETERODYNE: lower CPU usage.">
          <select
            value={form.channelizerType}
            onChange={e => setForm(f => f && { ...f, channelizerType: e.target.value })}
            className={selectClass}
          >
            {CHANNELIZER_OPTIONS.map(option => (
              <option key={option.value} value={option.value}>{option.label}</option>
            ))}
          </select>
        </Field>
        <Field label="RSPduo Selection Mode" hint="Applies only when an RSPduo tuner is connected.">
          <select
            value={form.rspDuoSelectionMode}
            onChange={e => setForm(f => f && { ...f, rspDuoSelectionMode: e.target.value })}
            className={selectClass}
          >
            {RSP_DUO_SELECTION_OPTIONS.map(option => (
              <option key={option.value} value={option.value}>{option.label}</option>
            ))}
          </select>
        </Field>
      </Card>
      <SaveBtn
        isPending={mutation.isPending}
        onClick={() => {
          const nextForm = cloneDirtyValue(form)
          reset()
          mutation.mutate(nextForm as unknown as Record<string, unknown>, {
            onSuccess: () => {
              syncSaved(nextForm)
              onSuccess()
            },
            onError,
          })
        }}
      />
    </div>
  )
}

// ── Audio section ─────────────────────────────────────────────────────────────

interface AudioForm {
  useAudioSegmentStartTone: boolean
  useAudioSegmentDropTone:  boolean
  startToneFrequency: string
  startToneVolume: string
  dropToneFrequency: string
  dropToneVolume: string
}

function AudioSection({ onDirtyChange }: DirtyAwareSectionProps) {
  const queryClient = useQueryClient()
  const { data, isLoading, error, mutation } = usePrefSection('audio')
  const [form, setForm] = useState<AudioForm | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const [deviceError, setDeviceError] = useState<string | null>(null)
  const [testToneError, setTestToneError] = useState<string | null>(null)
  const [testToneRequested, setTestToneRequested] = useState<string | null>(null)
  const { syncSaved } = useSectionDirtyState(form, onDirtyChange)

  // Device management
  const { data: devices } = useQuery({
    queryKey: ['audio', 'devices'],
    queryFn: audioApi.getDevices,
    staleTime: 30_000,
  })
  const deviceMutation = useMutation({
    mutationFn: (deviceId: string) => audioApi.setActiveDevice(deviceId),
    onMutate: () => setDeviceError(null),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['audio', 'devices'] })
    },
    onError: (e: unknown) => {
      setDeviceError(extractErrorMessage(e, 'Failed to set audio device.'))
      queryClient.invalidateQueries({ queryKey: ['audio', 'devices'] })
    },
  })
  const testToneMutation = useMutation({
    mutationFn: audioApi.playTestTone,
    onMutate: () => {
      setTestToneError(null)
      setTestToneRequested(null)
    },
    onSuccess: (_, request) => {
      setTestToneRequested(
        request.tone === 'PLAYBACK'
          ? 'Output device test tone requested.'
          : request.tone === 'START'
            ? 'Start tone test requested.'
            : 'Drop tone test requested.',
      )
    },
    onError: (e: unknown) => {
      setTestToneError(extractErrorMessage(e, 'Failed to play test tone.'))
    },
  })

  useEffect(() => {
    if (data) {
      const initialForm: AudioForm = {
        useAudioSegmentStartTone: (data.useAudioSegmentStartTone as boolean) ?? false,
        useAudioSegmentDropTone:  (data.useAudioSegmentDropTone as boolean)  ?? false,
        startToneFrequency:       (data.startToneFrequency as string)       ?? 'F700',
        startToneVolume:          (data.startToneVolume as string)          ?? 'V3',
        dropToneFrequency:        (data.dropToneFrequency as string)        ?? 'F500',
        dropToneVolume:           (data.dropToneVolume as string)           ?? 'V3',
      }
      setForm(initialForm)
      syncSaved(initialForm)
    }
  }, [data, syncSaved])

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>
  if (!form)     return null

  const activeDeviceId = devices?.find(device => device.active)?.id ?? ''
  const activeDevice = devices?.find(device => device.id === activeDeviceId) ?? null

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Output/Tones</h1>
      <FeedbackRow error={saveError} saved={saved} />
      {testToneError && <p className="text-sm text-red-400">{testToneError}</p>}
      {!testToneError && testToneRequested && <p className="text-sm text-green-400">{testToneRequested}</p>}

      <Card>
        <Field label="Audio Output Device">
          <div className="flex flex-wrap items-end gap-3">
            <div className="min-w-0 flex-1">
              {devices && devices.length > 0 ? (
                <select
                  value={activeDeviceId}
                  onChange={e => deviceMutation.mutate(e.target.value)}
                  className={selectClass}
                >
                  {devices.map(device => (
                    <option key={device.id} value={device.id}>{device.name}</option>
                  ))}
                </select>
              ) : (
                <p className="text-sm text-gray-500">No audio output devices found.</p>
              )}
            </div>
            <button
              onClick={() => testToneMutation.mutate({ tone: 'PLAYBACK' })}
              disabled={!activeDeviceId || testToneMutation.isPending}
              className={secondaryButtonClass}
            >
              {testToneMutation.isPending ? 'Testing…' : 'Test'}
            </button>
          </div>
        </Field>
        {deviceError && <p className="text-sm text-red-400" role="alert">{deviceError}</p>}
        {activeDevice && (
          <p className="text-xs text-gray-500">{activeDevice.description}</p>
        )}
      </Card>

      <Card>
        <h2 className="text-sm font-semibold text-gray-200">Audio Playback Insert Tones</h2>

        <div className="space-y-4 rounded-lg border border-gray-800 bg-gray-950/70 p-4">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div className="min-w-0 flex-1">
              <CheckboxField
                label="Start Tone"
                checked={form.useAudioSegmentStartTone}
                onChange={v => setForm(f => f && { ...f, useAudioSegmentStartTone: v })}
              />
            </div>
            <button
              onClick={() => testToneMutation.mutate({
                tone: 'START',
                frequency: form.startToneFrequency,
                volume: form.startToneVolume,
              })}
              disabled={!form.useAudioSegmentStartTone || testToneMutation.isPending}
              className={secondaryButtonClass}
            >
              {testToneMutation.isPending ? 'Testing…' : 'Test'}
            </button>
          </div>
          <div className="grid gap-4 md:grid-cols-2">
            <Field label="Frequency">
              <select
                value={form.startToneFrequency}
                onChange={e => setForm(f => f && { ...f, startToneFrequency: e.target.value })}
                className={selectClass}
              >
                {TONE_FREQUENCY_OPTIONS.map(option => (
                  <option key={option} value={option}>{formatToneFrequencyLabel(option)}</option>
                ))}
              </select>
            </Field>
            <Field label="Volume">
              <select
                value={form.startToneVolume}
                onChange={e => setForm(f => f && { ...f, startToneVolume: e.target.value })}
                className={selectClass}
              >
                {TONE_VOLUME_OPTIONS.map(option => (
                  <option key={option} value={option}>{formatToneVolumeLabel(option)}</option>
                ))}
              </select>
            </Field>
          </div>
        </div>

        <div className="space-y-4 rounded-lg border border-gray-800 bg-gray-950/70 p-4">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div className="min-w-0 flex-1">
              <CheckboxField
                label="Drop Tone - Do Not Monitor"
                checked={form.useAudioSegmentDropTone}
                onChange={v => setForm(f => f && { ...f, useAudioSegmentDropTone: v })}
              />
            </div>
            <button
              onClick={() => testToneMutation.mutate({
                tone: 'DROP',
                frequency: form.dropToneFrequency,
                volume: form.dropToneVolume,
              })}
              disabled={!form.useAudioSegmentDropTone || testToneMutation.isPending}
              className={secondaryButtonClass}
            >
              {testToneMutation.isPending ? 'Testing…' : 'Test'}
            </button>
          </div>
          <div className="grid gap-4 md:grid-cols-2">
            <Field label="Frequency">
              <select
                value={form.dropToneFrequency}
                onChange={e => setForm(f => f && { ...f, dropToneFrequency: e.target.value })}
                className={selectClass}
              >
                {TONE_FREQUENCY_OPTIONS.map(option => (
                  <option key={option} value={option}>{formatToneFrequencyLabel(option)}</option>
                ))}
              </select>
            </Field>
            <Field label="Volume">
              <select
                value={form.dropToneVolume}
                onChange={e => setForm(f => f && { ...f, dropToneVolume: e.target.value })}
                className={selectClass}
              >
                {TONE_VOLUME_OPTIONS.map(option => (
                  <option key={option} value={option}>{formatToneVolumeLabel(option)}</option>
                ))}
              </select>
            </Field>
          </div>
        </div>
      </Card>

      <SaveBtn
        isPending={mutation.isPending}
        onClick={() => {
          const nextForm = cloneDirtyValue(form)
          reset()
          mutation.mutate(nextForm as unknown as Record<string, unknown>, {
            onSuccess: () => {
              syncSaved(nextForm)
              onSuccess()
            },
            onError,
          })
        }}
      />
    </div>
  )
}

// ── Talkgroups section ────────────────────────────────────────────────────────

interface ProtocolEntry {
  format: string
  fixedWidth: boolean
  availableFormats: string[]
}

type TalkgroupsForm = Record<string, ProtocolEntry>

function TalkgroupsSection({ onDirtyChange }: DirtyAwareSectionProps) {
  const { data, isLoading, error, mutation } = usePrefSection('talkgroups')
  const [form, setForm] = useState<TalkgroupsForm | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const { syncSaved } = useSectionDirtyState(form, onDirtyChange)

  useEffect(() => {
    if (!data) return
    const next: TalkgroupsForm = {}
    for (const proto of Object.keys(data)) {
      const raw = data[proto] as Record<string, unknown> | undefined
      if (raw && typeof raw === 'object') {
        next[proto] = {
          format:           (raw.format as string)           ?? 'DECIMAL',
          fixedWidth:       (raw.fixedWidth as boolean)      ?? true,
          availableFormats: (raw.availableFormats as string[]) ?? ['DECIMAL'],
        }
      }
    }
    setForm(next)
    syncSaved(next)
  }, [data, syncSaved])

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>
  if (!form)     return null

  const setFormat    = (proto: string, v: string)  => setForm(f => f && { ...f, [proto]: { ...f[proto], format: v } })
  const setFixedWidth = (proto: string, v: boolean) => setForm(f => f && { ...f, [proto]: { ...f[proto], fixedWidth: v } })

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Talkgroup &amp; Radio ID</h1>
      <p className="text-sm text-gray-400">Configure how talkgroup and radio ID values are displayed for each protocol.</p>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <div className="grid grid-cols-[1fr_auto_auto] gap-x-4 gap-y-2 items-center">
          <span className="text-xs text-gray-500 uppercase tracking-wide">Protocol</span>
          <span className="text-xs text-gray-500 uppercase tracking-wide">Format</span>
          <span className="text-xs text-gray-500 uppercase tracking-wide">Fixed Width</span>
          {Object.keys(form).map(proto => {
            const entry = form[proto]
            return (
              <Fragment key={proto}>
                <span className="text-sm text-gray-300">{proto}</span>
                <select
                  value={entry.format}
                  onChange={e => setFormat(proto, e.target.value)}
                  className="bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm focus:outline-none focus:border-blue-500"
                >
                  {entry.availableFormats.map(f => (
                    <option key={f} value={f}>{f}</option>
                  ))}
                </select>
                <div className="flex justify-center">
                  <input
                    type="checkbox"
                    checked={entry.fixedWidth}
                    onChange={e => setFixedWidth(proto, e.target.checked)}
                    className="w-4 h-4 rounded border-gray-600 bg-gray-800 text-blue-500 focus:ring-0"
                  />
                </div>
              </Fragment>
            )
          })}
        </div>
      </Card>
      <SaveBtn
        isPending={mutation.isPending}
        onClick={() => {
          const nextForm = cloneDirtyValue(form)
          reset()
          mutation.mutate(nextForm as unknown as Record<string, unknown>, {
            onSuccess: () => {
              syncSaved(nextForm)
              onSuccess()
            },
            onError,
          })
        }}
      />
    </div>
  )
}

// ── JMBE section ──────────────────────────────────────────────────────────────

function JmbeSection({ onDirtyChange }: DirtyAwareSectionProps) {
  const queryClient = useQueryClient()
  const { data, isLoading, error } = useQuery({
    queryKey: ['jmbe'],
    queryFn:  jmbeApi.getStatus,
  })
  const { data: jmbePreferenceData, mutation: jmbePreferenceMutation } = usePrefSection('jmbe')
  const [libraryPath, setLibraryPath] = useState('')
  const [alertIfMissingLibraryRequired, setAlertIfMissingLibraryRequired] = useState(true)
  const [latestRelease, setLatestRelease] = useState<{ version: string; htmlUrl: string } | null>(null)
  const [latestReleaseError, setLatestReleaseError] = useState<string | null>(null)
  const [releaseChecking, setReleaseChecking] = useState(false)
  const [buildStatus, setBuildStatus] = useState<JmbeStatusDTO | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const {
    saveError: alertSaveError,
    saved: alertSaved,
    onSuccess: onAlertSaved,
    onError: onAlertSaveError,
    reset: resetAlertFeedback,
  } = useSaveState()
  const { syncSaved } = useSectionDirtyState(libraryPath, onDirtyChange)

  useEffect(() => {
    if (data) {
      const initialPath = data.libraryPath ?? ''
      setLibraryPath(initialPath)
      syncSaved(initialPath)
    }
  }, [data, syncSaved])

  useEffect(() => {
    if (typeof jmbePreferenceData?.alertIfMissingLibraryRequired === 'boolean') {
      setAlertIfMissingLibraryRequired(jmbePreferenceData.alertIfMissingLibraryRequired as boolean)
    }
  }, [jmbePreferenceData])

  // Sync build status from initial query data
  useEffect(() => {
    if (data?.building || data?.buildError) setBuildStatus(data)
  }, [data])

  // STOMP: live build progress
  useStompSubscription('/topic/jmbe/status', (msg) => {
    try {
      const update: JmbeStatusDTO = JSON.parse(msg.body)
      setBuildStatus(update)
      if (!update.building) {
        queryClient.invalidateQueries({ queryKey: ['jmbe'] })
      }
    } catch (err) {
      console.warn('Failed to parse STOMP message', err, msg.body)
    }
  })

  const saveMutation = useMutation({
    mutationFn: (path: string) => jmbeApi.setPath(path),
    onSuccess:  () => {
      queryClient.invalidateQueries({ queryKey: ['jmbe'] })
      onSuccess()
    },
    onError,
  })

  const downloadMutation = useMutation({
    mutationFn: jmbeApi.startDownload,
    onSuccess: (d) => setBuildStatus(d),
  })

  async function checkLatest() {
    setReleaseChecking(true)
    setLatestReleaseError(null)
    try {
      const r = await jmbeApi.getLatestRelease()
      setLatestRelease(r)
    } catch (error) {
      console.warn('Settings: failed to check latest JMBE release', error)
      setLatestReleaseError(error instanceof Error ? error.message : 'Failed to check the latest JMBE release.')
    }
    finally { setReleaseChecking(false) }
  }

  const isBuilding = buildStatus?.building ?? data?.building ?? false
  const buildOutput = buildStatus?.buildError ?? buildStatus?.buildLog ?? (isBuilding ? 'Starting…' : 'Build complete.')
  const hasBuildLog = (buildStatus?.buildLog?.length ?? 0) > 0
  const currentVersion = data?.version ?? '(empty)'
  const alertPreferenceLoaded = typeof jmbePreferenceData?.alertIfMissingLibraryRequired === 'boolean'

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">JMBE Audio Library</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <div className="flex items-center gap-3">
          <span className="text-sm text-gray-400">Status:</span>
          {data?.installed
            ? <span className="px-2 py-0.5 bg-green-900 text-green-300 text-xs rounded-full font-medium">Installed</span>
            : <span className="px-2 py-0.5 bg-yellow-900 text-yellow-300 text-xs rounded-full font-medium">Not Installed</span>
          }
        </div>
        <div className="grid gap-4 md:grid-cols-2">
          <Field label="Current Version">
            <div className="rounded border border-gray-700 bg-gray-800 px-3 py-2 text-sm text-gray-200">{currentVersion}</div>
          </Field>
          <Field label="Library Path" hint="Absolute path to the JMBE .jar file.">
            <input
              type="text"
              value={libraryPath}
              onChange={e => setLibraryPath(e.target.value)}
              placeholder="/path/to/jmbe.jar"
              className={inputClass}
            />
          </Field>
        </div>
        <CheckboxField
          label="Alert when decoder requires missing JMBE library"
          checked={alertIfMissingLibraryRequired}
          disabled={!alertPreferenceLoaded || jmbePreferenceMutation.isPending}
          onChange={(value) => {
            const previousValue = alertIfMissingLibraryRequired
            setAlertIfMissingLibraryRequired(value)
            resetAlertFeedback()
            jmbePreferenceMutation.mutate({ alertIfMissingLibraryRequired: value }, {
              onSuccess: () => {
                onAlertSaved()
              },
              onError: (mutationError) => {
                setAlertIfMissingLibraryRequired(previousValue)
                onAlertSaveError(mutationError)
              },
            })
          }}
        />
        <FeedbackRow error={alertSaveError} saved={alertSaved} />
      </Card>
      <div className="flex flex-wrap gap-3">
        <SaveBtn
          isPending={saveMutation.isPending}
          onClick={() => {
            const nextPath = cloneDirtyValue(libraryPath)
            reset()
            saveMutation.mutate(nextPath, {
              onSuccess: () => {
                syncSaved(nextPath)
                onSuccess()
              },
              onError,
            })
          }}
        />
        <button
          onClick={() => {
            const previousPath = libraryPath
            const nextPath = ''
            setLibraryPath(nextPath)
            reset()
            saveMutation.mutate(nextPath, {
              onSuccess: () => {
                syncSaved(nextPath)
                onSuccess()
              },
              onError: (mutationError) => {
                setLibraryPath(previousPath)
                onError(mutationError)
              },
            })
          }}
          disabled={saveMutation.isPending || !data?.libraryPath}
          className={secondaryButtonClass}
        >
          Reset
        </button>
      </div>

      {/* Download & Build */}
      <Card>
        <h2 className="text-sm font-semibold text-gray-200 mb-3">Download &amp; Build JMBE</h2>
        <p className="text-xs text-gray-400 mb-4">
          Automatically download the latest JMBE release from GitHub and build the library jar.
        </p>
        <div className="flex gap-3 flex-wrap items-center">
          <button
            onClick={checkLatest}
            disabled={releaseChecking}
            className={secondaryButtonClass}
          >
            {releaseChecking ? 'Checking…' : 'Check For Library Update'}
          </button>
          {latestRelease && (
            <span className="text-sm text-gray-300">
              Latest:{' '}
              <a
                href={latestRelease.htmlUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="text-blue-400 hover:underline"
              >
                {latestRelease.version}
              </a>
            </span>
          )}
          {latestReleaseError && <span className="text-sm text-red-400">{latestReleaseError}</span>}
          <button
            onClick={() => downloadMutation.mutate()}
            disabled={isBuilding || downloadMutation.isPending}
            className="px-3 py-1.5 text-sm bg-blue-700 hover:bg-blue-600 disabled:opacity-50 text-white rounded-md transition-colors"
          >
            {isBuilding ? 'Building…' : 'Download & Build'}
          </button>
        </div>

        {/* Progress bar */}
        {isBuilding && (
          <div className="mt-4 space-y-2">
            <div className="flex justify-between text-xs text-gray-400">
              <span>Build progress</span>
              <span>{buildStatus?.buildProgress ?? 0}%</span>
            </div>
            <div className="w-full bg-gray-700 rounded-full h-2">
              <div
                className="bg-blue-500 h-2 rounded-full transition-all duration-300"
                style={{ width: `${buildStatus?.buildProgress ?? 0}%` }}
              />
            </div>
          </div>
        )}

        {buildStatus?.buildError && (
          <p className="mt-3 text-sm text-red-400">{buildStatus.buildError}</p>
        )}

        {/* Build log */}
        {(hasBuildLog || (!isBuilding && !!buildStatus)) && (
          <div className="mt-3">
            <p className="text-xs text-gray-400 mb-1">Build log</p>
            <pre
              className="bg-gray-900 text-gray-300 text-xs rounded p-3 max-h-48 overflow-y-auto whitespace-pre-wrap"
              style={{ overflowWrap: 'break-word' }}
            >
              {buildOutput}
            </pre>
          </div>
        )}
      </Card>
    </div>
  )
}

// ── Calibration section ────────────────────────────────────────────────────────

function CalibrationSection() {
  const queryClient = useQueryClient()
  const { data, isLoading, error } = useQuery({
    queryKey: ['calibration'],
    queryFn:  calibrationApi.getStatus,
  })
  const [liveStatus, setLiveStatus] = useState<CalibrationStatusDTO | null>(null)

  // STOMP: live progress during calibration run
  useStompSubscription('/topic/calibration/status', (msg) => {
    try {
      const update: CalibrationStatusDTO = JSON.parse(msg.body)
      setLiveStatus(update)
      if (!update.running) {
        queryClient.invalidateQueries({ queryKey: ['calibration'] })
      }
    } catch (err) {
      console.warn('Failed to parse calibration status STOMP message', err, msg.body)
    }
  })

  const runMutation = useMutation({
    mutationFn: calibrationApi.run,
    onSuccess: (d) => setLiveStatus(d),
  })

  const resetMutation = useMutation({
    mutationFn: calibrationApi.reset,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['calibration'] }),
  })

  const vectorMutation = useMutation({
    mutationFn: (enabled: boolean) => calibrationApi.updatePreferences({ vectorEnabled: enabled }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['calibration'] }),
  })

  const hideMutation = useMutation({
    mutationFn: (hide: boolean) => calibrationApi.updatePreferences({ hideDialog: hide }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['calibration'] }),
  })

  const status = liveStatus ?? data
  const isRunning = status?.running ?? false
  const pendingCount = status?.pendingCount ?? 0
  const totalCount = status?.totalCount ?? 0
  const percentComplete = status?.percentComplete ?? 0

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load calibration status.</p>

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Vector Calibration</h1>

      <Card>
        <h2 className="text-sm font-semibold text-gray-200 mb-3">CPU Vector SIMD Preferences</h2>
        <div className="space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm text-gray-200">Enable SIMD Vector Operations</p>
              <p className="text-xs text-gray-500">Allow sdrtrunk to use optimized vector operations when supported by your CPU.</p>
            </div>
            <button
              role="switch"
              aria-checked={status?.vectorEnabled ?? true}
              aria-label="Enable SIMD Vector Operations"
              onClick={() => vectorMutation.mutate(!(status?.vectorEnabled ?? true))}
              className={`relative inline-flex h-6 w-11 items-center rounded-full transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-400 focus-visible:ring-offset-2 focus-visible:ring-offset-gray-900 ${
                (status?.vectorEnabled ?? true) ? 'bg-blue-600' : 'bg-gray-600'
              }`}
            >
              <span
                className={`inline-block h-4 w-4 transform rounded-full bg-white transition-transform ${
                  (status?.vectorEnabled ?? true) ? 'translate-x-6' : 'translate-x-1'
                }`}
              />
            </button>
          </div>

          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm text-gray-200">Don't Show Calibration Dialog When New Calibrations Are Available</p>
              <p className="text-xs text-gray-500">Hide the prompt when new calibrations are available at startup.</p>
            </div>
            <button
              role="switch"
              aria-checked={status?.hideDialog ?? false}
              aria-label="Hide Calibration Dialog"
              onClick={() => hideMutation.mutate(!(status?.hideDialog ?? false))}
              className={`relative inline-flex h-6 w-11 items-center rounded-full transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-400 focus-visible:ring-offset-2 focus-visible:ring-offset-gray-900 ${
                (status?.hideDialog ?? false) ? 'bg-blue-600' : 'bg-gray-600'
              }`}
            >
              <span
                className={`inline-block h-4 w-4 transform rounded-full bg-white transition-transform ${
                  (status?.hideDialog ?? false) ? 'translate-x-6' : 'translate-x-1'
                }`}
              />
            </button>
          </div>
        </div>
      </Card>

      <Card>
        <h2 className="text-sm font-semibold text-gray-200 mb-3">Calibration Status</h2>
        <div className="flex items-center gap-4 mb-4">
          <span className="text-sm text-white font-medium">{pendingCount} Calibrations To Perform</span>
        </div>

        <div className="flex gap-3 flex-wrap">
          <button
            onClick={() => runMutation.mutate()}
            disabled={isRunning || pendingCount === 0 || runMutation.isPending}
            className="px-3 py-1.5 text-sm bg-blue-700 hover:bg-blue-600 disabled:opacity-50 text-white rounded-md transition-colors"
          >
            {isRunning ? 'Calibrating…' : 'Calibrate'}
          </button>
          <button
            onClick={() => resetMutation.mutate()}
            disabled={isRunning || pendingCount === totalCount || resetMutation.isPending}
            className="px-3 py-1.5 text-sm bg-gray-700 hover:bg-gray-600 disabled:opacity-50 text-white rounded-md transition-colors"
          >
            Reset All Calibrations
          </button>
        </div>

        {isRunning && (
          <div className="mt-4 space-y-2">
            {status?.currentCalibration && (
              <p className="text-xs text-gray-400">
                Calibrating: <span className="text-gray-200">{status.currentCalibration}</span>
              </p>
            )}
            <div className="flex justify-between text-xs text-gray-400">
              <span>Progress</span>
              <span>{percentComplete}%</span>
            </div>
            <div className="w-full bg-gray-700 rounded-full h-2">
              <div
                className="bg-blue-500 h-2 rounded-full transition-all duration-300"
                style={{ width: `${percentComplete}%` }}
              />
            </div>
          </div>
        )}

        {!isRunning && liveStatus && liveStatus.pendingCount === 0 && (
          <p className="mt-3 text-xs text-green-400">Calibration complete. Restart sdrtrunk to apply new settings.</p>
        )}
      </Card>
    </div>
  )
}

// ── Notifications section ─────────────────────────────────────────────────────

function NotificationsSection() {
  const enabled    = useNotificationsStore(s => s.enabled)
  const setEnabled = useNotificationsStore(s => s.setEnabled)
  const [permission, setPermission] = useState<NotificationPermission | 'unsupported'>(
    typeof Notification === 'undefined' ? 'unsupported' : Notification.permission,
  )
  const [permissionLoading, setPermissionLoading] = useState(false)

  async function requestPermission() {
    if (typeof Notification === 'undefined') return
    setPermissionLoading(true)
    try {
      const result = await Notification.requestPermission()
      setPermission(result)
      if (result === 'granted') {
        setEnabled(true)
      }
    } finally {
      setPermissionLoading(false)
    }
  }

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Notifications</h1>
      <Card>
        <p className="text-xs text-gray-500 uppercase tracking-wide">Desktop Notifications</p>
        <p className="text-sm text-gray-400">
          Show a desktop notification when a channel becomes active (new call begins). Requires
          browser permission.
        </p>

        {permission === 'unsupported' && (
          <p className="text-xs text-amber-400">Your browser does not support the Notification API.</p>
        )}

        {permission === 'denied' && (
          <p className="text-xs text-red-400">
            Notification permission was denied. Enable it in your browser site settings and reload
            the page.
          </p>
        )}

        {permission === 'default' && (
          <button
            onClick={requestPermission}
            disabled={permissionLoading}
            className="px-3 py-1.5 bg-blue-600 hover:bg-blue-500 text-white text-sm rounded transition-colors disabled:cursor-not-allowed disabled:opacity-60"
          >
            {permissionLoading ? 'Requesting permission…' : 'Grant notification permission'}
          </button>
        )}

        {permission === 'granted' && (
          <CheckboxField
            label="Notify when a channel becomes active"
            checked={enabled}
            onChange={setEnabled}
            hint="A silent desktop notification appears each time a channel starts processing."
          />
        )}
      </Card>

      <Card>
        <p className="text-xs text-gray-500 uppercase tracking-wide">Keyboard Shortcuts</p>
        <div className="text-sm text-gray-400 space-y-2">
          <p>
            Shortcuts are active whenever focus is not in a text field.
          </p>
          <table className="w-full text-left border-collapse">
            <thead>
              <tr>
                <th className="py-1 pr-4 text-xs text-gray-500 font-medium w-20">Key</th>
                <th className="py-1 text-xs text-gray-500 font-medium">Action</th>
              </tr>
            </thead>
            <tbody>
              <tr className="border-t border-gray-800">
                <td className="py-1.5 pr-4">
                  <kbd className="px-1.5 py-0.5 bg-gray-800 border border-gray-700 rounded text-xs font-mono text-gray-300">k</kbd>
                </td>
                <td className="py-1.5 text-gray-300">Toggle audio play / stop</td>
              </tr>
              <tr className="border-t border-gray-800">
                <td className="py-1.5 pr-4">
                  <kbd className="px-1.5 py-0.5 bg-gray-800 border border-gray-700 rounded text-xs font-mono text-gray-300">m</kbd>
                </td>
                <td className="py-1.5 text-gray-300">Toggle mute</td>
              </tr>
            </tbody>
          </table>
        </div>
      </Card>
    </div>
  )
}
