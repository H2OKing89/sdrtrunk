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

const SECTIONS = [
  { key: 'application',   label: 'Application' },
  { key: 'web',           label: 'Web Server' },
  { key: 'directories',   label: 'Directories' },
  { key: 'display',       label: 'Display' },
  { key: 'calls',         label: 'Calls' },
  { key: 'recording',     label: 'Recording' },
  { key: 'mp3',           label: 'MP3' },
  { key: 'tuners',        label: 'Tuners' },
  { key: 'notifications', label: 'Notifications' },
  { key: 'audio',       label: 'Audio' },
  { key: 'talkgroups',  label: 'Talkgroups' },
  { key: 'jmbe',        label: 'JMBE' },
  { key: 'calibration', label: 'Calibration' },
]

// ── Layout ────────────────────────────────────────────────────────────────────

export function Settings() {
  const { section } = useParams<{ section?: string }>()
  const active = SECTIONS.some(s => s.key === section) ? section! : 'application'
  const [sectionDirty, setSectionDirty] = useState(false)
  const { navigationConfirmOpen, confirmNavigation, cancelNavigation } = useDirtyGuard(sectionDirty)

  return (
    <div className="flex gap-6">
      <aside className="w-44 shrink-0">
        <p className="text-xs text-gray-500 uppercase tracking-wide mb-2 px-3">Settings</p>
        <nav className="space-y-0.5">
          {SECTIONS.map(s => (
            <NavLink
              key={s.key}
              to={`/settings/${s.key}`}
              className={({ isActive }) =>
                `block px-3 py-2 rounded text-sm font-medium transition-colors ` +
                (isActive || active === s.key
                  ? 'bg-blue-600 text-white'
                  : 'text-gray-400 hover:text-white hover:bg-gray-800')
              }
            >
              {s.label}
            </NavLink>
          ))}
        </nav>
      </aside>

      <div className="flex-1 min-w-0">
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
        {/* These sections persist changes immediately and intentionally bypass form-style dirty tracking. */}
        {active === 'calibration'   && <CalibrationSection />}
        {active === 'notifications' && <NotificationsSection />}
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
  label, checked, onChange, hint,
}: { label: string; checked: boolean; onChange: (v: boolean) => void; hint?: string }) {
  return (
    <label className="flex items-start gap-3 cursor-pointer">
      <input
        type="checkbox"
        checked={checked}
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
        <Field label="Channel Auto-Start Timeout (seconds)" hint="Set to 0 to disable.">
          <input
            type="number" min={0} value={form.channelAutoStartTimeout}
            onChange={e => setForm(f => f && { ...f, channelAutoStartTimeout: parseInt(e.target.value, 10) || 0 })}
            className={inputClass}
          />
        </Field>
        <CheckboxField
          label="Automatic Diagnostic Monitoring"
          hint="Periodically collect CPU, memory, and thread diagnostics."
          checked={form.automaticDiagnosticMonitoring}
          onChange={v => setForm(f => f && { ...f, automaticDiagnosticMonitoring: v })}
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
  applicationLogs: string
  recordings: string
  eventLogs: string
  screenCaptures: string
  playlists: string
  streaming: string
}

const DIR_FIELDS: { key: keyof DirsForm; label: string }[] = [
  { key: 'applicationLogs', label: 'Application Logs' },
  { key: 'recordings',      label: 'Recordings' },
  { key: 'eventLogs',       label: 'Event Logs' },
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
        applicationLogs: (data.applicationLogs as string) ?? '',
        recordings:      (data.recordings as string)      ?? '',
        eventLogs:       (data.eventLogs as string)       ?? '',
        screenCaptures:  (data.screenCaptures as string)  ?? '',
        playlists:       (data.playlists as string)       ?? '',
        streaming:       (data.streaming as string)       ?? '',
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

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">Directories</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        {DIR_FIELDS.map(({ key, label }) => (
          <Field key={key} label={label}>
            <input type="text" value={form[key]} onChange={str(key)} className={inputClass} />
          </Field>
        ))}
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
      <h1 className="text-xl font-bold text-white">Display</h1>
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
      <h1 className="text-xl font-bold text-white">Calls</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <p className="text-xs text-gray-500 uppercase tracking-wide">Duplicate Detection</p>
        <CheckboxField
          label="Detect duplicate calls by talkgroup"
          checked={form.duplicateCallDetectionByTalkgroupEnabled}
          onChange={tog('duplicateCallDetectionByTalkgroupEnabled')}
        />
        <CheckboxField
          label="Detect duplicate calls by radio ID"
          checked={form.duplicateCallDetectionByRadioEnabled}
          onChange={tog('duplicateCallDetectionByRadioEnabled')}
        />
      </Card>
      <Card>
        <p className="text-xs text-gray-500 uppercase tracking-wide">Duplicate Suppression</p>
        <CheckboxField
          label="Suppress duplicate audio playback"
          checked={form.duplicatePlaybackSuppressionEnabled}
          onChange={tog('duplicatePlaybackSuppressionEnabled')}
        />
        <CheckboxField
          label="Suppress duplicate recording"
          checked={form.duplicateRecordingSuppressionEnabled}
          onChange={tog('duplicateRecordingSuppressionEnabled')}
        />
        <CheckboxField
          label="Suppress duplicate streaming"
          checked={form.duplicateStreamingSuppressionEnabled}
          onChange={tog('duplicateStreamingSuppressionEnabled')}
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
      <h1 className="text-xl font-bold text-white">Recording</h1>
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

const MP3_SETTINGS = ['CBR_16', 'CBR_32', 'ABR_56', 'VBR_5', 'VBR_7']
const SAMPLE_RATES = [
  'SR_8000', 'SR_16000', 'SR_22050', 'SR_44100',
  'SR_32_8000', 'SR_32_16000', 'SR_32_22050', 'SR_32_44100',
]

function Mp3Section({ onDirtyChange }: DirtyAwareSectionProps) {
  const { data, isLoading, error, mutation } = usePrefSection('mp3')
  const [form, setForm] = useState<{ mp3Setting: string; audioSampleRate: string } | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const { syncSaved } = useSectionDirtyState(form, onDirtyChange)

  useEffect(() => {
    if (data) {
      const initialForm = {
        mp3Setting:      (data.mp3Setting as string)      ?? 'CBR_32',
        audioSampleRate: (data.audioSampleRate as string) ?? 'SR_8000',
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
      <h1 className="text-xl font-bold text-white">MP3</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <Field label="MP3 Quality Setting">
          <select
            value={form.mp3Setting}
            onChange={e => setForm(f => f && { ...f, mp3Setting: e.target.value })}
            className={selectClass}
          >
            {MP3_SETTINGS.map(v => <option key={v} value={v}>{v}</option>)}
          </select>
        </Field>
        <Field label="Audio Sample Rate">
          <select
            value={form.audioSampleRate}
            onChange={e => setForm(f => f && { ...f, audioSampleRate: e.target.value })}
            className={selectClass}
          >
            {SAMPLE_RATES.map(v => <option key={v} value={v}>{v}</option>)}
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
            <option value="POLYPHASE">POLYPHASE</option>
            <option value="HETERODYNE">HETERODYNE</option>
          </select>
        </Field>
        <Field label="RSPduo Selection Mode" hint="Applies only when an RSPduo tuner is connected.">
          <select
            value={form.rspDuoSelectionMode}
            onChange={e => setForm(f => f && { ...f, rspDuoSelectionMode: e.target.value })}
            className={selectClass}
          >
            <option value="DUAL">DUAL</option>
            <option value="SINGLE_1">SINGLE_1</option>
            <option value="SINGLE_2">SINGLE_2</option>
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
}

function AudioSection({ onDirtyChange }: DirtyAwareSectionProps) {
  const queryClient = useQueryClient()
  const { data, isLoading, error, mutation } = usePrefSection('audio')
  const [form, setForm] = useState<AudioForm | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const [deviceError, setDeviceError] = useState<string | null>(null)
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

  useEffect(() => {
    if (data) {
      const initialForm: AudioForm = {
        useAudioSegmentStartTone: (data.useAudioSegmentStartTone as boolean) ?? false,
        useAudioSegmentDropTone:  (data.useAudioSegmentDropTone as boolean)  ?? false,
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
      <h1 className="text-xl font-bold text-white">Audio</h1>
      <FeedbackRow error={saveError} saved={saved} />

      <Card>
        <CheckboxField
          label="Play tone at audio segment start"
          checked={form.useAudioSegmentStartTone}
          onChange={v => setForm(f => f && { ...f, useAudioSegmentStartTone: v })}
        />
        <CheckboxField
          label="Play tone on audio segment drop"
          checked={form.useAudioSegmentDropTone}
          onChange={v => setForm(f => f && { ...f, useAudioSegmentDropTone: v })}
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

      {/* Output device picker */}
      <h2 className="text-base font-semibold text-white mt-6">Output Device</h2>
      <p className="text-sm text-gray-400">
        Select the Java Sound output device used for local audio playback.
      </p>
      {deviceError && (
        <p className="text-sm text-red-400" role="alert">{deviceError}</p>
      )}
      <Card>
        {devices && devices.length > 0 ? (
          <div className="space-y-2">
            {devices.map(d => (
              <label key={d.id} className="flex items-start gap-3 cursor-pointer group">
                <input
                  type="radio"
                  name="audioDevice"
                  checked={d.active}
                  onChange={() => deviceMutation.mutate(d.id)}
                  className="mt-0.5 w-4 h-4 accent-blue-500 cursor-pointer"
                />
                <div>
                  <span className="text-sm text-white group-hover:text-blue-300 transition-colors">
                    {d.name}
                    {d.active && (
                      <span className="ml-2 text-xs text-emerald-400">(active)</span>
                    )}
                  </span>
                  <p className="text-xs text-gray-500 mt-0.5">{d.description}</p>
                </div>
              </label>
            ))}
          </div>
        ) : (
          <p className="text-sm text-gray-500">No audio output devices found.</p>
        )}
      </Card>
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
      <h1 className="text-xl font-bold text-white">Talkgroups</h1>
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
  const [libraryPath, setLibraryPath] = useState('')
  const [latestRelease, setLatestRelease] = useState<{ version: string; htmlUrl: string } | null>(null)
  const [latestReleaseError, setLatestReleaseError] = useState<string | null>(null)
  const [releaseChecking, setReleaseChecking] = useState(false)
  const [buildStatus, setBuildStatus] = useState<JmbeStatusDTO | null>(null)
  const { saveError, saved, onSuccess, onError, reset } = useSaveState()
  const { syncSaved } = useSectionDirtyState(libraryPath, onDirtyChange)

  useEffect(() => {
    if (data) {
      const initialPath = data.libraryPath ?? ''
      setLibraryPath(initialPath)
      syncSaved(initialPath)
    }
  }, [data, syncSaved])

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

  if (isLoading) return <p className="text-gray-400 text-sm">Loading…</p>
  if (error)     return <p className="text-red-400 text-sm">Failed to load.</p>

  return (
    <div className="space-y-5">
      <h1 className="text-xl font-bold text-white">JMBE</h1>
      <FeedbackRow error={saveError} saved={saved} />
      <Card>
        <div className="flex items-center gap-3">
          <span className="text-sm text-gray-400">Status:</span>
          {data?.installed
            ? <span className="px-2 py-0.5 bg-green-900 text-green-300 text-xs rounded-full font-medium">Installed</span>
            : <span className="px-2 py-0.5 bg-yellow-900 text-yellow-300 text-xs rounded-full font-medium">Not Installed</span>
          }
        </div>
        <Field label="Library Path" hint="Absolute path to the JMBE .jar file.">
          <input
            type="text"
            value={libraryPath}
            onChange={e => setLibraryPath(e.target.value)}
            placeholder="/path/to/jmbe.jar"
            className={inputClass}
          />
        </Field>
      </Card>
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
            className="px-3 py-1.5 text-sm bg-gray-700 hover:bg-gray-600 disabled:opacity-50 text-white rounded-md transition-colors"
          >
            {releaseChecking ? 'Checking…' : 'Check Latest Version'}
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
      <h1 className="text-xl font-bold text-white">Calibration</h1>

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
              <p className="text-sm text-gray-200">Hide Calibration Dialog</p>
              <p className="text-xs text-gray-500">Don't show the dialog when new calibrations are available at startup.</p>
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
          <span className="text-sm text-gray-400">Pending:</span>
          <span className="text-sm text-white font-medium">{pendingCount} / {totalCount}</span>
          {pendingCount === 0 && (
            <span className="px-2 py-0.5 bg-green-900 text-green-300 text-xs rounded-full font-medium">All calibrated</span>
          )}
        </div>

        <div className="flex gap-3 flex-wrap">
          <button
            onClick={() => runMutation.mutate()}
            disabled={isRunning || pendingCount === 0 || runMutation.isPending}
            className="px-3 py-1.5 text-sm bg-blue-700 hover:bg-blue-600 disabled:opacity-50 text-white rounded-md transition-colors"
          >
            {isRunning ? 'Calibrating…' : 'Run Calibration'}
          </button>
          <button
            onClick={() => resetMutation.mutate()}
            disabled={isRunning || pendingCount === totalCount || resetMutation.isPending}
            className="px-3 py-1.5 text-sm bg-gray-700 hover:bg-gray-600 disabled:opacity-50 text-white rounded-md transition-colors"
          >
            Reset All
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
