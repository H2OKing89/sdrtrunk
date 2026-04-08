import { startTransition, useDeferredValue, useEffect, useMemo, useState } from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  aliasesApi,
  getApiErrorMessage,
  radioReferenceApi,
  type RadioReferenceImportResultDTO,
  type RadioReferenceLoginStatusDTO,
  type RadioReferenceSystemDetailsDTO,
} from '../api/client'

const inputClass =
  'w-full rounded-lg border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white focus:border-orange-500 focus:outline-none'
const selectClass =
  'w-full rounded-lg border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white focus:border-orange-500 focus:outline-none'
const sectionClass = 'rounded-2xl border border-gray-800 bg-gray-950/80 p-5 shadow-[0_16px_48px_rgba(0,0,0,0.28)]'
const subtleButtonClass =
  'rounded-lg border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-gray-200 transition hover:border-gray-500 hover:text-white disabled:cursor-not-allowed disabled:opacity-50'
const primaryButtonClass =
  'rounded-lg bg-orange-600 px-4 py-2 text-sm font-semibold text-white transition hover:bg-orange-500 disabled:cursor-not-allowed disabled:opacity-50'

interface SelectionState {
  countryId: number | null
  stateId: number | null
  countyId: number | null
  systemId: number | null
}

interface LoginFormState {
  username: string
  password: string
  storeCredentials: boolean
}

interface ImportState {
  aliasListName: string
  importChannels: boolean
  importTalkgroups: boolean
  channelMode: 'CONTROL' | 'CONTROL_AND_ALTERNATES' | 'ALL'
  channelGrouping: 'SINGLE' | 'FOR_EACH'
  markEncryptedTalkgroupsDoNotMonitor: boolean
}

const emptySelection: SelectionState = {
  countryId: null,
  stateId: null,
  countyId: null,
  systemId: null,
}

function useRadioLogin() {
  const [loginForm, setLoginForm] = useState<LoginFormState>({
    username: '',
    password: '',
    storeCredentials: true,
  })
  const [loginError, setLoginError] = useState<string | null>(null)

  return {
    loginForm,
    setLoginForm,
    loginError,
    setLoginError,
  }
}

function useRadioImport() {
  const [importDefaultsHydrated, setImportDefaultsHydrated] = useState(false)
  const [importState, setImportState] = useState<ImportState>({
    aliasListName: '',
    importChannels: true,
    importTalkgroups: true,
    channelMode: 'CONTROL_AND_ALTERNATES',
    channelGrouping: 'SINGLE',
    markEncryptedTalkgroupsDoNotMonitor: true,
  })
  const [importError, setImportError] = useState<string | null>(null)
  const [importResult, setImportResult] = useState<RadioReferenceImportResultDTO | null>(null)

  return {
    importDefaultsHydrated,
    setImportDefaultsHydrated,
    importState,
    setImportState,
    importError,
    setImportError,
    importResult,
    setImportResult,
  }
}

function useSelectionState() {
  const [selection, setSelection] = useState<SelectionState>(emptySelection)
  const [selectionHydrated, setSelectionHydrated] = useState(false)
  const [selectedSiteIds, setSelectedSiteIds] = useState<number[]>([])
  const [selectedTalkgroupIds, setSelectedTalkgroupIds] = useState<number[]>([])
  const [talkgroupSearch, setTalkgroupSearch] = useState('')
  const deferredTalkgroupSearch = useDeferredValue(talkgroupSearch)
  const [categoryId, setCategoryId] = useState<number | null>(null)

  const selectedSiteSet = useMemo(() => new Set(selectedSiteIds), [selectedSiteIds])
  const selectedTalkgroupSet = useMemo(() => new Set(selectedTalkgroupIds), [selectedTalkgroupIds])

  return {
    selection,
    setSelection,
    selectionHydrated,
    setSelectionHydrated,
    selectedSiteIds,
    setSelectedSiteIds,
    selectedTalkgroupIds,
    setSelectedTalkgroupIds,
    selectedSiteSet,
    selectedTalkgroupSet,
    talkgroupSearch,
    setTalkgroupSearch,
    deferredTalkgroupSearch,
    categoryId,
    setCategoryId,
  }
}

export function RadioReference() {
  const queryClient = useQueryClient()
  const {
    selection,
    setSelection,
    selectionHydrated,
    setSelectionHydrated,
    selectedSiteIds,
    setSelectedSiteIds,
    selectedTalkgroupIds,
    setSelectedTalkgroupIds,
    selectedSiteSet,
    selectedTalkgroupSet,
    talkgroupSearch,
    setTalkgroupSearch,
    deferredTalkgroupSearch,
    categoryId,
    setCategoryId,
  } = useSelectionState()
  const { loginForm, setLoginForm, loginError, setLoginError } = useRadioLogin()
  const {
    importDefaultsHydrated,
    setImportDefaultsHydrated,
    importState,
    setImportState,
    importError,
    setImportError,
    importResult,
    setImportResult,
  } = useRadioImport()

  const browserQuery = useQuery({
    queryKey: ['radioReference', 'browser', selection.countryId, selection.stateId, selection.countyId, selection.systemId],
    queryFn: () => radioReferenceApi.getSystems({
      countryId: selection.countryId ?? undefined,
      stateId: selection.stateId ?? undefined,
      countyId: selection.countyId ?? undefined,
      systemId: selection.systemId ?? undefined,
    }),
    retry: false,
    placeholderData: keepPreviousData,
  })

  const aliasListsQuery = useQuery({
    queryKey: ['aliases', 'lists'],
    queryFn: aliasesApi.getLists,
  })

  const loginMutation = useMutation({
    mutationFn: radioReferenceApi.login,
    onMutate: () => setLoginError(null),
    onSuccess: status => {
      setLoginForm(current => ({
        ...current,
        username: status.userName ?? current.username,
        password: '',
        storeCredentials: status.storeCredentials,
      }))
      setSelection(emptySelection)
      setSelectionHydrated(false)
      setImportDefaultsHydrated(false)
      setSelectedSiteIds([])
      setSelectedTalkgroupIds([])
      setCategoryId(null)
      setTalkgroupSearch('')
      setImportResult(null)
      queryClient.invalidateQueries({ queryKey: ['radioReference'] })
    },
    onError: error => setLoginError(getApiErrorMessage(error, 'RadioReference login failed.')),
  })

  const importMutation = useMutation({
    mutationFn: radioReferenceApi.importSystem,
    onMutate: () => {
      setImportError(null)
      setImportResult(null)
    },
    onSuccess: result => {
      setImportResult(result)
      queryClient.invalidateQueries({ queryKey: ['channels'] })
      queryClient.invalidateQueries({ queryKey: ['aliases'] })
      queryClient.invalidateQueries({ queryKey: ['radioReference'] })
    },
    onError: error => setImportError(getApiErrorMessage(error, 'RadioReference import failed.')),
  })

  const browser = browserQuery.data
  const browserError = browserQuery.error ? getApiErrorMessage(browserQuery.error, 'Failed to load RadioReference data.') : null
  const aliasListNames = aliasListsQuery.data ?? []
  const countryOptions = browser?.countries ?? []
  const browserCountryId = browser?.selectedCountryId ?? null
  const browserStateId = browser?.selectedStateId ?? null
  const browserCountyId = browser?.selectedCountyId ?? null
  const browserSystemId = browser?.selectedSystemId ?? null
  const countrySelectionMatches = browserCountryId === selection.countryId
  const stateSelectionMatches = countrySelectionMatches && browserStateId === selection.stateId
  const hierarchySelectionMatches = stateSelectionMatches && browserCountyId === selection.countyId
  const systemSelectionMatches = hierarchySelectionMatches && browserSystemId === selection.systemId
  const availableStates = countrySelectionMatches ? browser?.states ?? [] : []
  const availableCounties = stateSelectionMatches ? browser?.counties ?? [] : []
  const availableSystems = hierarchySelectionMatches ? browser?.systems ?? [] : []
  const selectedSystem = systemSelectionMatches ? browser?.selectedSystem ?? null : null
  const systemSummary = systemSelectionMatches
    ? availableSystems.find(system => system.systemId === selection.systemId) ?? null
    : null
  const selectedCountryName = countryOptions.find(country => country.id === selection.countryId)?.name ?? null
  const selectedStateName = availableStates.find(state => state.id === selection.stateId)?.name ?? null
  const selectedCountyName = availableCounties.find(county => county.id === selection.countyId)?.name ?? null
  const selectedSystemContext = [
    selectedCountryName,
    selectedStateName,
    selectedCountyName ?? (selection.stateId !== null ? 'Statewide systems' : null),
  ].filter((label): label is string => Boolean(label))
  const hierarchySelectionPending = Boolean(browser) && !hierarchySelectionMatches
  const systemSelectionPending = selection.systemId !== null && !systemSelectionMatches
  const filteredTalkgroups = useMemo(() => {
    if (!selectedSystem) return []
    const term = deferredTalkgroupSearch.trim().toLowerCase()
    return selectedSystem.talkgroups.filter(talkgroup => {
      if (categoryId !== null && talkgroup.categoryId !== categoryId) {
        return false
      }

      if (!term) {
        return true
      }

      const haystacks = [
        talkgroup.formattedValue,
        talkgroup.alphaTag,
        talkgroup.description,
        talkgroup.categoryName,
        talkgroup.encryption,
        talkgroup.mode,
        talkgroup.tags.join(' '),
      ]

      return haystacks.some(value => value?.toLowerCase().includes(term))
    })
  }, [selectedSystem, categoryId, deferredTalkgroupSearch])
  const allSelected = useMemo(
    () => filteredTalkgroups.length > 0 && filteredTalkgroups.every(talkgroup => selectedTalkgroupSet.has(talkgroup.talkgroupId)),
    [filteredTalkgroups, selectedTalkgroupSet],
  )

  useEffect(() => {
    if (!browser || selectionHydrated) {
      return
    }

    const newCountryId = browser.selectedCountryId ?? null
    const newStateId = browser.selectedStateId ?? null
    const newCountyId = browser.selectedCountyId ?? null
    const newSystemId = browser.selectedSystemId ?? null

    // The server already resolved the preferred IDs and returned the full
    // browser payload. Pre-seed the cache for the resolved-ID key so that
    // when setSelection changes the query key below, the new key instantly
    // finds data and skips a redundant second network round-trip.
    queryClient.setQueryData(
      ['radioReference', 'browser', newCountryId, newStateId, newCountyId, newSystemId],
      browser,
    )

    setSelection({
      countryId: newCountryId,
      stateId: newStateId,
      countyId: newCountyId,
      systemId: newSystemId,
    })
    setSelectionHydrated(true)
  }, [browser, selectionHydrated, queryClient, setSelection])

  useEffect(() => {
    if (!browser) {
      return
    }

    setLoginForm(current => ({
      ...current,
      username: current.username || browser.status.userName || '',
      storeCredentials: browser.status.storeCredentials,
    }))
  }, [browser, setLoginForm])

  useEffect(() => {
    if (!browser || importDefaultsHydrated) {
      return
    }

    const nextAliasListName = importState.aliasListName || aliasListNames[0] || ''

    setImportState(current => ({
      ...current,
      aliasListName: current.aliasListName || nextAliasListName,
      markEncryptedTalkgroupsDoNotMonitor: browser.status.encryptedTalkgroupsDoNotMonitor,
    }))

    if (nextAliasListName) {
      setImportDefaultsHydrated(true)
    }
  }, [aliasListNames, browser, importDefaultsHydrated, importState.aliasListName])

  useEffect(() => {
    if (!selectedSystem) {
      setSelectedSiteIds([])
      setSelectedTalkgroupIds([])
      setCategoryId(null)
      setTalkgroupSearch('')
      return
    }

    const availableSiteIds = new Set(selectedSystem.sites.map(site => site.siteId))
    const availableTalkgroupIds = new Set(selectedSystem.talkgroups.map(talkgroup => talkgroup.talkgroupId))
    setSelectedSiteIds(current => current.filter(id => availableSiteIds.has(id)))
    setSelectedTalkgroupIds(current => current.filter(id => availableTalkgroupIds.has(id)))
  }, [selectedSystem])

  const selectedSystemId = selectedSystem?.systemId ?? null
  const selectedSystemIsLtr = selectedSystem?.ltr ?? false

  useEffect(() => {
    if (!selectedSystemId || !selectedSystemIsLtr) {
      return
    }

    setImportState(current => ({
      ...current,
      channelMode: 'ALL',
      channelGrouping: 'FOR_EACH',
    }))
  }, [selectedSystemId, selectedSystemIsLtr])

  const importBlockedReason = getImportBlockedReason(selectedSystem, importState, selectedSiteIds, selectedTalkgroupIds)
  const selectedSiteSummary = `${selectedSiteIds.length} site${selectedSiteIds.length === 1 ? '' : 's'} selected`
  const selectedTalkgroupSummary = `${selectedTalkgroupIds.length} talkgroup${selectedTalkgroupIds.length === 1 ? '' : 's'} selected`
  const importStatusLabel = importBlockedReason ? 'Action Needed' : 'Ready to Import'
  const importStatusClass = importBlockedReason
    ? 'border-amber-800 bg-amber-950/40 text-amber-200'
    : 'border-emerald-800 bg-emerald-950/50 text-emerald-200'

  if (browserQuery.isLoading && !browser) {
    return (
      <div className="flex items-center gap-2 text-sm text-gray-400">
        <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-gray-500" />
        Loading RadioReference…
      </div>
    )
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 xl:flex-row xl:items-end xl:justify-between">
        <div>
          <p className="text-xs font-semibold uppercase tracking-[0.24em] text-orange-300/80">Integrations</p>
          <h1 className="mt-2 text-3xl font-semibold tracking-tight text-white">RadioReference</h1>
          <p className="mt-2 max-w-3xl text-sm leading-6 text-gray-400">
            Sign in with a premium RadioReference account, browse statewide or county systems, and import selected
            sites and talkgroups into the active playlist.
          </p>
        </div>

        {browser && (
          <div className={`rounded-full border px-4 py-2 text-xs font-semibold uppercase tracking-[0.2em] ${statusTone(browser.status)}`}>
            {statusLabel(browser.status)}
          </div>
        )}
      </div>

      {browserError && (
        <div className="rounded-xl border border-red-900/70 bg-red-950/40 px-4 py-3 text-sm text-red-200">
          {browserError}
        </div>
      )}

      <div className="grid gap-6 xl:grid-cols-[minmax(360px,420px)_minmax(0,1fr)]">
        <div className="space-y-6">
          <section className={sectionClass}>
            <div className="flex items-start justify-between gap-4">
              <div>
                <h2 className="text-lg font-semibold text-white">Account</h2>
                <p className="mt-1 text-sm text-gray-400">Stored credentials are optional. The import flow requires a premium account.</p>
              </div>
              {browser && (
                <div className="text-right text-xs text-gray-400">
                  <div>{browser.status.userName ?? 'Not signed in'}</div>
                  <div>{browser.status.accountExpires ? `Expires ${browser.status.accountExpires}` : 'No premium session'}</div>
                </div>
              )}
            </div>

            <div className="mt-5 space-y-4">
              <div>
                <label className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Username</label>
                <input
                  value={loginForm.username}
                  onChange={event => setLoginForm(current => ({ ...current, username: event.target.value }))}
                  className={inputClass}
                  autoComplete="username"
                />
              </div>

              <div>
                <label className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Password</label>
                <input
                  type="password"
                  value={loginForm.password}
                  onChange={event => setLoginForm(current => ({ ...current, password: event.target.value }))}
                  className={inputClass}
                  autoComplete="current-password"
                />
              </div>

              <label className="flex items-start gap-3 rounded-xl border border-gray-800 bg-black/20 px-3 py-3 text-sm text-gray-300">
                <input
                  type="checkbox"
                  checked={loginForm.storeCredentials}
                  onChange={event => setLoginForm(current => ({ ...current, storeCredentials: event.target.checked }))}
                  className="mt-0.5 h-4 w-4 rounded border-gray-600 bg-gray-900 text-orange-500"
                />
                <span>
                  <span className="block font-medium text-white">Store credentials locally</span>
                  <span className="mt-1 block text-xs text-gray-500">Matches the desktop RadioReference preference behavior.</span>
                </span>
              </label>

              {loginError && <p className="text-sm text-red-300">{loginError}</p>}

              <button
                onClick={() => loginMutation.mutate({
                  username: loginForm.username.trim(),
                  password: loginForm.password,
                  storeCredentials: loginForm.storeCredentials,
                })}
                disabled={loginMutation.isPending || !loginForm.username.trim() || !loginForm.password}
                className={primaryButtonClass}
              >
                {loginMutation.isPending ? 'Signing in…' : 'Sign in to RadioReference'}
              </button>
            </div>

            {browser && !browser.status.premiumAccount && (
              <div className="mt-4 rounded-xl border border-amber-900/70 bg-amber-950/40 px-4 py-3 text-sm text-amber-200">
                Premium access is required for system browsing and import. The account is signed in but does not have
                an active premium subscription.
              </div>
            )}
          </section>

          <section className={sectionClass}>
            <div className="flex items-center justify-between gap-4">
              <div>
                <h2 className="text-lg font-semibold text-white">Browse</h2>
                <p className="mt-1 text-sm text-gray-400">Choose a country, then narrow to a state or county before selecting a system.</p>
              </div>
              {browser && (
                <span className="rounded-full border border-gray-800 bg-gray-900 px-3 py-1 text-xs uppercase tracking-[0.18em] text-gray-400">
                  {browser.systemScope === 'COUNTY' ? 'County Systems' : 'State Systems'}
                </span>
              )}
            </div>

            <div className="mt-5 space-y-4">
              <SelectField
                label="Country"
                value={selection.countryId}
                onChange={value => {
                  setSelection({ countryId: value, stateId: null, countyId: null, systemId: null })
                  setSelectedSiteIds([])
                  setSelectedTalkgroupIds([])
                }}
                options={countryOptions}
              />

              <SelectField
                label="State"
                value={selection.stateId}
                allowEmpty
                onChange={value => {
                  setSelection(current => ({ ...current, stateId: value, countyId: null, systemId: null }))
                  setSelectedSiteIds([])
                  setSelectedTalkgroupIds([])
                }}
                options={availableStates}
                disabled={!selection.countryId}
                emptyLabel="Select a state"
              />

              <SelectField
                label="County"
                value={selection.countyId}
                allowEmpty
                onChange={value => {
                  setSelection(current => ({ ...current, countyId: value, systemId: null }))
                  setSelectedSiteIds([])
                  setSelectedTalkgroupIds([])
                }}
                options={availableCounties}
                disabled={!selection.stateId}
                emptyLabel="Show statewide systems"
              />
            </div>

            <div className="mt-5 rounded-2xl border border-gray-800 bg-black/30">
              <div className="border-b border-gray-800 px-4 py-3 text-xs uppercase tracking-[0.18em] text-gray-500">
                Systems {!hierarchySelectionPending ? `(${availableSystems.length})` : ''}
              </div>

              {hierarchySelectionPending ? (
                <div className="px-4 py-5 text-sm text-gray-500">Updating systems for the current selection…</div>
              ) : availableSystems.length === 0 ? (
                <div className="px-4 py-5 text-sm text-gray-500">Select a state or county to load systems.</div>
              ) : (
                <div className="max-h-88 overflow-auto p-2">
                  {availableSystems.map(system => {
                    const isActive = system.systemId === selection.systemId

                    return (
                      <button
                        key={system.systemId}
                        onClick={() => {
                          setSelection(current => ({ ...current, systemId: system.systemId }))
                          setSelectedSiteIds([])
                          setSelectedTalkgroupIds([])
                          setImportResult(null)
                        }}
                        className={`mb-2 w-full rounded-xl border px-4 py-3 text-left transition last:mb-0 ${
                          isActive
                            ? 'border-orange-500/70 bg-orange-500/10 text-white'
                            : 'border-gray-800 bg-gray-950 text-gray-200 hover:border-gray-600 hover:bg-gray-900'
                        }`}
                      >
                        <div className="flex items-start justify-between gap-4">
                          <div>
                            <div className="font-medium">{system.name ?? `System ${system.systemId}`}</div>
                            <div className="mt-1 text-xs text-gray-500">
                              {[system.type, system.flavor, system.voice].filter(Boolean).join(' • ') || 'Unknown protocol'}
                            </div>
                          </div>
                          <span className={`rounded-full px-2 py-1 text-[10px] font-semibold uppercase tracking-[0.16em] ${
                            system.supported
                              ? 'border border-emerald-800 bg-emerald-950/50 text-emerald-200'
                              : 'border border-amber-800 bg-amber-950/40 text-amber-200'
                          }`}>
                            {system.supported ? 'Supported' : 'Unsupported'}
                          </span>
                        </div>
                      </button>
                    )
                  })}
                </div>
              )}
            </div>
          </section>
        </div>

        <div className="space-y-6">
          <section className={sectionClass}>
            <div className="flex flex-col gap-3 lg:flex-row lg:items-start lg:justify-between">
              <div>
                <p className="text-xs uppercase tracking-[0.2em] text-gray-500">Selected System</p>
                {selectedSystemContext.length > 0 && (
                  <p className="mt-2 text-xs uppercase tracking-[0.18em] text-orange-300/80">{selectedSystemContext.join(' / ')}</p>
                )}
                <h2 className="mt-2 text-2xl font-semibold text-white">{systemSelectionPending ? 'Loading system…' : selectedSystem?.name ?? 'Choose a system'}</h2>
                <p className="mt-2 text-sm text-gray-400">
                  {systemSelectionPending
                    ? 'Refreshing system details for the current browse selection.'
                    : selectedSystem
                    ? [selectedSystem.type, selectedSystem.flavor, selectedSystem.voice].filter(Boolean).join(' • ') || 'Unknown protocol'
                    : 'System details, sites, and talkgroups appear here after you choose a system.'}
                </p>
              </div>

              {selectedSystem && (
                <div className="grid grid-cols-2 gap-3 text-right text-xs text-gray-400">
                  <div>
                    <div className="text-[10px] uppercase tracking-[0.18em] text-gray-500">Sites</div>
                    <div className="mt-1 text-lg font-semibold text-white">{selectedSystem.sites.length}</div>
                  </div>
                  <div>
                    <div className="text-[10px] uppercase tracking-[0.18em] text-gray-500">Talkgroups</div>
                    <div className="mt-1 text-lg font-semibold text-white">{selectedSystem.talkgroups.length}</div>
                  </div>
                </div>
              )}
            </div>

            {selectedSystem && !selectedSystem.supported && (
              <div className="mt-4 rounded-xl border border-amber-900/70 bg-amber-950/30 px-4 py-3 text-sm text-amber-200">
                This system uses a protocol the current web import flow cannot map into sdrtrunk channels or aliases.
              </div>
            )}

            {systemSummary && (
              <div className="mt-5 flex flex-wrap gap-2">
                <Badge label={`System ${systemSummary.systemId}`} />
                {systemSummary.type && <Badge label={systemSummary.type} />}
                {systemSummary.flavor && <Badge label={systemSummary.flavor} />}
                {systemSummary.voice && <Badge label={systemSummary.voice} />}
              </div>
            )}
          </section>

          <div className="grid gap-6 2xl:grid-cols-[minmax(0,380px)_minmax(0,1fr)]">
            <section className={sectionClass}>
              <div className="flex items-center justify-between gap-4">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <h2 className="text-lg font-semibold text-white">Sites</h2>
                    {selectedSystem && <Badge label={`${selectedSiteIds.length} selected`} tone={selectedSiteIds.length > 0 ? 'warm' : 'neutral'} />}
                  </div>
                  <p className="mt-1 text-sm text-gray-400">Select one or more sites to turn into channel configurations.</p>
                </div>
                <div className="flex gap-2">
                  <button
                    onClick={() => setSelectedSiteIds(selectedSystem?.sites.map(site => site.siteId) ?? [])}
                    disabled={!selectedSystem || selectedSystem.sites.length === 0}
                    className={subtleButtonClass}
                  >
                    All
                  </button>
                  <button
                    onClick={() => setSelectedSiteIds([])}
                    disabled={selectedSiteIds.length === 0}
                    className={subtleButtonClass}
                  >
                    Clear
                  </button>
                </div>
              </div>

              {!selectedSystem ? (
                <div className="mt-5 rounded-xl border border-dashed border-gray-800 px-4 py-6 text-sm text-gray-500">
                  Select a system to review available sites.
                </div>
              ) : selectedSystem.sites.length === 0 ? (
                <div className="mt-5 rounded-xl border border-dashed border-gray-800 px-4 py-6 text-sm text-gray-500">
                  The selected system does not expose any sites through the RadioReference API.
                </div>
              ) : (
                <div className="mt-5 max-h-168 space-y-3 overflow-auto pr-1">
                  {selectedSystem.sites.map(site => {
                    const controlCount = site.frequencies.filter(frequency => frequency.control).length
                    const alternateCount = site.frequencies.filter(frequency => frequency.alternate).length

                    return (
                      <label
                        key={site.siteId}
                        className={`block rounded-2xl border px-4 py-4 transition ${
                          selectedSiteSet.has(site.siteId)
                            ? 'border-orange-500/70 bg-orange-500/10'
                            : 'border-gray-800 bg-black/20 hover:border-gray-600'
                        }`}
                      >
                        <div className="flex items-start gap-3">
                          <input
                            type="checkbox"
                            checked={selectedSiteSet.has(site.siteId)}
                            onChange={() => setSelectedSiteIds(current => toggleId(current, site.siteId))}
                            className="mt-1 h-4 w-4 rounded border-gray-600 bg-gray-900 text-orange-500"
                          />
                          <div className="min-w-0 flex-1">
                            <div className="flex flex-wrap items-center gap-2">
                              <span className="font-medium text-white">{site.description ?? `Site ${site.siteFormatted ?? site.siteId}`}</span>
                              {site.simulcast && <Badge label="Simulcast" tone="warm" />}
                            </div>
                            <p className="mt-1 text-xs text-gray-500">
                              {[site.countyName, site.systemFormatted, site.rfssFormatted, site.siteFormatted].filter(Boolean).join(' • ') || 'No site metadata'}
                            </p>
                            <div className="mt-3 grid grid-cols-3 gap-2 text-xs text-gray-400">
                              <div>
                                <div className="uppercase tracking-[0.18em] text-gray-500">Frequencies</div>
                                <div className="mt-1 text-sm text-white">{site.frequencies.length}</div>
                              </div>
                              <div>
                                <div className="uppercase tracking-[0.18em] text-gray-500">Control</div>
                                <div className="mt-1 text-sm text-white">{controlCount}</div>
                              </div>
                              <div>
                                <div className="uppercase tracking-[0.18em] text-gray-500">Alternate</div>
                                <div className="mt-1 text-sm text-white">{alternateCount}</div>
                              </div>
                            </div>
                          </div>
                        </div>
                      </label>
                    )
                  })}
                </div>
              )}
            </section>

            <section className={sectionClass}>
              <div className="flex flex-col gap-4 lg:flex-row lg:items-end lg:justify-between">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <h2 className="text-lg font-semibold text-white">Talkgroups</h2>
                    {selectedSystem && <Badge label={`${selectedTalkgroupIds.length} selected`} tone={selectedTalkgroupIds.length > 0 ? 'warm' : 'neutral'} />}
                  </div>
                  <p className="mt-1 text-sm text-gray-400">Filter by category or search by value, alias tag, description, mode, or tags.</p>
                </div>
                <div className="flex flex-wrap gap-2">
                  <button
                    onClick={() => startTransition(() => setSelectedTalkgroupIds(current => [...new Set([...current, ...filteredTalkgroups.map(tg => tg.talkgroupId)])]))}
                    disabled={!selectedSystem || filteredTalkgroups.length === 0}
                    className={subtleButtonClass}
                  >
                    Select Visible
                  </button>
                  <button
                    onClick={() => setSelectedTalkgroupIds([])}
                    disabled={selectedTalkgroupIds.length === 0}
                    className={subtleButtonClass}
                  >
                    Clear
                  </button>
                </div>
              </div>

              <div className="mt-5 grid gap-4 lg:grid-cols-[minmax(0,1fr)_220px]">
                <input
                  value={talkgroupSearch}
                  onChange={event => setTalkgroupSearch(event.target.value)}
                  className={inputClass}
                  placeholder="Search talkgroups, alpha tags, descriptions, or tags"
                />

                <select
                  value={categoryId ?? ''}
                  onChange={event => setCategoryId(parseOptionalNumber(event.target.value))}
                  className={selectClass}
                  disabled={!selectedSystem || selectedSystem.talkgroupCategories.length === 0}
                >
                  <option value="">All Categories</option>
                  {(selectedSystem?.talkgroupCategories ?? []).map(category => (
                    <option key={category.talkgroupCategoryId} value={category.talkgroupCategoryId}>
                      {category.name ?? `Category ${category.talkgroupCategoryId}`}
                    </option>
                  ))}
                </select>
              </div>

              {!selectedSystem ? (
                <div className="mt-5 rounded-xl border border-dashed border-gray-800 px-4 py-6 text-sm text-gray-500">
                  Select a system to review available talkgroups.
                </div>
              ) : filteredTalkgroups.length === 0 ? (
                <div className="mt-5 rounded-xl border border-dashed border-gray-800 px-4 py-6 text-sm text-gray-500">
                  No talkgroups match the current filters.
                </div>
              ) : (
                <div className="mt-5 max-h-96 overflow-auto rounded-xl border border-gray-800">
                  <table className="w-full text-sm">
                    <thead className="sticky top-0 z-10 border-b border-gray-800 bg-gray-950">
                      <tr>
                        <th className="px-3 py-2 text-left">
                          <input
                            type="checkbox"
                            checked={allSelected}
                            onChange={() => {
                              if (allSelected) {
                                startTransition(() => {
                                  setSelectedTalkgroupIds(current => current.filter(id => !filteredTalkgroups.some(tg => tg.talkgroupId === id)))
                                })
                              } else {
                                startTransition(() => setSelectedTalkgroupIds(current => [...new Set([...current, ...filteredTalkgroups.map(tg => tg.talkgroupId)])]))
                              }
                            }}
                            className="h-4 w-4 rounded border-gray-600 bg-gray-900 text-orange-500"
                          />
                        </th>
                        <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-gray-400">TG</th>
                        <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-gray-400">Alpha Tag</th>
                        <th className="hidden px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-gray-400 md:table-cell">Description</th>
                        <th className="hidden px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-gray-400 lg:table-cell">Category</th>
                        <th className="px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-gray-400">Mode / Enc</th>
                      </tr>
                    </thead>
                    <tbody>
                      {filteredTalkgroups.map(talkgroup => {
                        const selected = selectedTalkgroupSet.has(talkgroup.talkgroupId)
                        return (
                          <tr
                            key={talkgroup.talkgroupId}
                            onClick={() => setSelectedTalkgroupIds(current => toggleId(current, talkgroup.talkgroupId))}
                            className={`cursor-pointer border-b border-gray-800/60 transition last:border-0 ${selected ? 'bg-orange-500/10 hover:bg-orange-500/15' : 'hover:bg-white/5'}`}
                          >
                            <td className="px-3 py-2">
                              <input
                                type="checkbox"
                                checked={selected}
                                onChange={() => setSelectedTalkgroupIds(current => toggleId(current, talkgroup.talkgroupId))}
                                onClick={event => event.stopPropagation()}
                                className="h-4 w-4 rounded border-gray-600 bg-gray-900 text-orange-500"
                              />
                            </td>
                            <td className="px-3 py-2 font-mono text-xs text-orange-300">{talkgroup.formattedValue ?? talkgroup.talkgroupId}</td>
                            <td className="px-3 py-2">
                              <div className="flex flex-wrap items-center gap-1.5">
                                <span className="font-medium text-white">{talkgroup.alphaTag || '—'}</span>
                                {talkgroup.aliased && <Badge label="Aliased" />}
                              </div>
                            </td>
                            <td className="hidden px-3 py-2 text-gray-400 md:table-cell">{talkgroup.description || '—'}</td>
                            <td className="hidden px-3 py-2 lg:table-cell">
                              {talkgroup.categoryName ? <Badge label={talkgroup.categoryName} /> : <span className="text-gray-600">—</span>}
                            </td>
                            <td className="px-3 py-2">
                              <div className="flex flex-wrap gap-1">
                                {talkgroup.mode && <Badge label={`Mode ${talkgroup.mode}`} />}
                                {talkgroup.encryption && <Badge label={talkgroup.encryption} tone={talkgroup.encryption === 'Encrypted' ? 'danger' : 'neutral'} />}
                              </div>
                            </td>
                          </tr>
                        )
                      })}
                    </tbody>
                  </table>
                </div>
              )}
            </section>
          </div>

          <section className={sectionClass}>
            <div className="flex items-start justify-between gap-4">
              <div>
                <h2 className="text-lg font-semibold text-white">Import</h2>
                <p className="mt-1 text-sm text-gray-400">Import selected sites as channels and selected talkgroups as aliases.</p>
              </div>
              <span className={`rounded-full border px-3 py-1 text-[10px] font-semibold uppercase tracking-[0.16em] ${importStatusClass}`}>
                {importStatusLabel}
              </span>
            </div>

            <div className="mt-5 space-y-4">
              <div>
                <label className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Alias List</label>
                <input
                  list="rr-alias-lists"
                  value={importState.aliasListName}
                  onChange={event => setImportState(current => ({ ...current, aliasListName: event.target.value }))}
                  className={inputClass}
                  placeholder="Public Safety"
                />
                <datalist id="rr-alias-lists">
                  {aliasListNames.map(name => (
                    <option key={name} value={name} />
                  ))}
                </datalist>
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <label className="flex items-start gap-3 rounded-xl border border-gray-800 bg-black/20 px-3 py-3 text-sm text-gray-300">
                  <input
                    type="checkbox"
                    checked={importState.importChannels}
                    onChange={event => setImportState(current => ({ ...current, importChannels: event.target.checked }))}
                    className="mt-0.5 h-4 w-4 rounded border-gray-600 bg-gray-900 text-orange-500"
                  />
                  <span>
                    <span className="block font-medium text-white">Import channels</span>
                    <span className="mt-1 block text-xs text-gray-500">Creates channel configurations from the selected sites.</span>
                  </span>
                </label>

                <label className="flex items-start gap-3 rounded-xl border border-gray-800 bg-black/20 px-3 py-3 text-sm text-gray-300">
                  <input
                    type="checkbox"
                    checked={importState.importTalkgroups}
                    onChange={event => setImportState(current => ({ ...current, importTalkgroups: event.target.checked }))}
                    className="mt-0.5 h-4 w-4 rounded border-gray-600 bg-gray-900 text-orange-500"
                  />
                  <span>
                    <span className="block font-medium text-white">Import talkgroups as aliases</span>
                    <span className="mt-1 block text-xs text-gray-500">Creates aliases in the chosen alias list; skips duplicates.</span>
                  </span>
                </label>
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <div>
                  <label className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Channel Mode</label>
                  <select
                    value={selectedSystem?.ltr ? 'ALL' : importState.channelMode}
                    onChange={event => setImportState(current => ({
                      ...current,
                      channelMode: event.target.value as ImportState['channelMode'],
                    }))}
                    className={selectClass}
                    disabled={!selectedSystem || !importState.importChannels || selectedSystem.ltr}
                  >
                    <option value="CONTROL">Control Only</option>
                    <option value="CONTROL_AND_ALTERNATES">Control + Alternates</option>
                    <option value="ALL">All Site Frequencies</option>
                  </select>
                </div>

                <div>
                  <label className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Channel Grouping</label>
                  <select
                    value={selectedSystem?.ltr ? 'FOR_EACH' : importState.channelGrouping}
                    onChange={event => setImportState(current => ({
                      ...current,
                      channelGrouping: event.target.value as ImportState['channelGrouping'],
                    }))}
                    className={selectClass}
                    disabled={!selectedSystem || !importState.importChannels || selectedSystem.ltr}
                  >
                    <option value="SINGLE">One channel per site</option>
                    <option value="FOR_EACH">One channel per frequency</option>
                  </select>
                </div>
              </div>

              <label className="flex items-start gap-3 rounded-xl border border-gray-800 bg-black/20 px-3 py-3 text-sm text-gray-300">
                <input
                  type="checkbox"
                  checked={importState.markEncryptedTalkgroupsDoNotMonitor}
                  onChange={event => setImportState(current => ({
                    ...current,
                    markEncryptedTalkgroupsDoNotMonitor: event.target.checked,
                  }))}
                  className="mt-0.5 h-4 w-4 rounded border-gray-600 bg-gray-900 text-orange-500"
                />
                <span>
                  <span className="block font-medium text-white">Mark fully encrypted talkgroups as do-not-monitor</span>
                  <span className="mt-1 block text-xs text-gray-500">Uses the same import preference available in the desktop RadioReference editor.</span>
                </span>
              </label>

              {selectedSystem?.ltr && (
                <p className="text-xs text-amber-200">LTR systems always import all frequencies and create one channel per frequency.</p>
              )}

              {selectedSystem?.hybridMotorolaP25 && importState.channelMode === 'CONTROL' && (
                <p className="text-xs text-amber-200">Hybrid Motorola P25 systems import voice channels when control-only mode is selected.</p>
              )}

              {importError && <p className="text-sm text-red-300">{importError}</p>}

              {importResult && (
                <div className="rounded-xl border border-emerald-900/70 bg-emerald-950/30 px-4 py-3 text-sm text-emerald-100">
                  <p>
                    Imported {importResult.channelsCreated} channel{importResult.channelsCreated === 1 ? '' : 's'} and{' '}
                    {importResult.aliasesCreated} alias{importResult.aliasesCreated === 1 ? '' : 'es'}.
                  </p>
                  {(importResult.channelsSkipped > 0 || importResult.aliasesSkipped > 0) && (
                    <p className="mt-1 text-emerald-200/80">
                      Skipped {importResult.channelsSkipped} duplicate channel{importResult.channelsSkipped === 1 ? '' : 's'} and{' '}
                      {importResult.aliasesSkipped} duplicate alias{importResult.aliasesSkipped === 1 ? '' : 'es'}.
                    </p>
                  )}
                  {importResult.warnings.length > 0 && (
                    <div className="mt-2 space-y-1 text-xs text-emerald-200/80">
                      {importResult.warnings.map((warning, i) => (
                        <p key={`${warning}-${i}`}>{warning}</p>
                      ))}
                    </div>
                  )}
                </div>
              )}

              <div className="rounded-xl border border-gray-800 bg-black/20 px-4 py-3">
                <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
                  <div>
                    <div className="text-xs uppercase tracking-[0.18em] text-gray-500">Selection Summary</div>
                    <div className="mt-2 flex flex-wrap gap-2">
                      <Badge label={selectedSiteSummary} tone={selectedSiteIds.length > 0 ? 'warm' : 'neutral'} />
                      <Badge label={selectedTalkgroupSummary} tone={selectedTalkgroupIds.length > 0 ? 'warm' : 'neutral'} />
                    </div>
                  </div>
                  <p className={`max-w-xl text-sm ${importBlockedReason ? 'text-gray-400' : 'text-emerald-200'}`}>
                    {importBlockedReason ?? 'Selection and import settings look valid.'}
                  </p>
                </div>
              </div>

              <button
                onClick={() => {
                  if (!selectedSystem) {
                    return
                  }

                  importMutation.mutate({
                    countryId: selection.countryId ?? undefined,
                    stateId: selection.stateId ?? undefined,
                    countyId: selection.countyId ?? undefined,
                    systemId: selectedSystem.systemId,
                    aliasListName: importState.aliasListName.trim(),
                    siteIds: selectedSiteIds,
                    talkgroupIds: selectedTalkgroupIds,
                    importChannels: importState.importChannels,
                    importTalkgroups: importState.importTalkgroups,
                    channelMode: selectedSystem.ltr ? 'ALL' : importState.channelMode,
                    channelGrouping: selectedSystem.ltr ? 'FOR_EACH' : importState.channelGrouping,
                    markEncryptedTalkgroupsDoNotMonitor: importState.markEncryptedTalkgroupsDoNotMonitor,
                  })
                }}
                disabled={importMutation.isPending || importBlockedReason !== null}
                className={primaryButtonClass}
              >
                {importMutation.isPending ? 'Importing…' : 'Import Selection'}
              </button>
            </div>
          </section>
        </div>
      </div>
    </div>
  )
}

function SelectField({
  label,
  value,
  onChange,
  options,
  disabled = false,
  allowEmpty = false,
  emptyLabel = 'None',
}: {
  label: string
  value: number | null
  onChange: (value: number | null) => void
  options: { id: number; name: string }[]
  disabled?: boolean
  allowEmpty?: boolean
  emptyLabel?: string
}) {
  return (
    <div>
      <label className="mb-1 block text-xs uppercase tracking-wide text-gray-500">{label}</label>
      <select
        value={value ?? ''}
        onChange={event => onChange(parseOptionalNumber(event.target.value))}
        className={selectClass}
        disabled={disabled}
      >
        {allowEmpty && <option value="">{emptyLabel}</option>}
        {options.map(option => (
          <option key={option.id} value={option.id}>
            {option.name}
          </option>
        ))}
      </select>
    </div>
  )
}

function Badge({ label, tone = 'neutral' }: { label: string; tone?: 'neutral' | 'warm' | 'danger' }) {
  const toneClass =
    tone === 'warm'
      ? 'border-orange-900/70 bg-orange-950/40 text-orange-200'
      : tone === 'danger'
        ? 'border-red-900/70 bg-red-950/40 text-red-200'
        : 'border-gray-700 bg-gray-900 text-gray-300'

  return <span className={`rounded-full border px-2 py-1 text-[10px] font-semibold uppercase tracking-[0.16em] ${toneClass}`}>{label}</span>
}

function parseOptionalNumber(value: string): number | null {
  if (!value.trim()) {
    return null
  }

  const parsed = Number.parseInt(value, 10)
  return Number.isNaN(parsed) ? null : parsed
}

function toggleId(current: number[], id: number): number[] {
  return current.includes(id) ? current.filter(candidate => candidate !== id) : [...current, id]
}

function statusTone(status: RadioReferenceLoginStatusDTO): string {
  if (status.premiumAccount) {
    return 'border-emerald-800 bg-emerald-950/50 text-emerald-200'
  }

  if (status.available) {
    return 'border-amber-800 bg-amber-950/40 text-amber-200'
  }

  if (status.hasStoredCredentials) {
    return 'border-red-900/70 bg-red-950/40 text-red-200'
  }

  return 'border-gray-700 bg-gray-900 text-gray-300'
}

function statusLabel(status: RadioReferenceLoginStatusDTO): string {
  switch (status.loginStatus) {
    case 'VALID_PREMIUM':
      return 'Premium Ready'
    case 'EXPIRED_PREMIUM':
      return 'Premium Expired'
    case 'INVALID_LOGIN':
      return 'Login Invalid'
    default:
      return status.hasStoredCredentials ? 'Needs Reauth' : 'Signed Out'
  }
}

function getImportBlockedReason(
  selectedSystem: RadioReferenceSystemDetailsDTO | null,
  importState: ImportState,
  selectedSiteIds: number[],
  selectedTalkgroupIds: number[],
): string | null {
  if (!selectedSystem) {
    return 'Select a system to import.'
  }

  if (!selectedSystem.supported) {
    return 'The selected system is not supported by sdrtrunk.'
  }

  if (importState.importTalkgroups && !importState.aliasListName.trim()) {
    return 'Enter or select an alias list name.'
  }

  if (!importState.importChannels && !importState.importTalkgroups) {
    return 'Enable channel import, talkgroup import, or both.'
  }

  if (importState.importChannels && selectedSiteIds.length === 0) {
    return 'Select at least one site.'
  }

  if (importState.importTalkgroups && selectedTalkgroupIds.length === 0) {
    return 'Select at least one talkgroup.'
  }

  return null
}