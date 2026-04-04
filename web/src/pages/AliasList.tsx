import { useRef } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { aliasesApi, type AliasDTO, type AliasIdentifierDTO } from '../api/client'

const COLOR_HEX_RE = /^#[0-9A-Fa-f]{3}$|^#[0-9A-Fa-f]{6}$|^#[0-9A-Fa-f]{8}$/
const MAX_WARNED_ALIAS_FALLBACK_KEYS = 500

function formatIdentifier(id: AliasIdentifierDTO): string {
  const type = id.type ?? 'UNKNOWN'
  if (id.value !== null && id.value !== undefined && id.protocol) {
    return `${id.protocol}:${id.value}`
  }
  if (id.minValue !== null && id.minValue !== undefined && id.maxValue !== null && id.maxValue !== undefined && id.protocol) {
    return `${id.protocol}:${id.minValue}–${id.maxValue}`
  }
  if (id.esn) return `ESN:${id.esn}`
  if (id.channelName) return id.channelName
  if (id.dcsCode) return `DCS:${id.dcsCode}`
  if (id.displayValue) return id.displayValue
  if (id.status !== null && id.status !== undefined) return `${type}:${id.status}`
  return type
}

function getAliasRowKey(alias: AliasDTO, warnedFallbackKeys: Set<string>): string {
  if (alias.uuid) {
    return alias.uuid
  }

  const fallbackKey = `${alias.aliasListName ?? ''}:${alias.name ?? ''}:${[...(alias.identifiers ?? [])].map(formatIdentifier).sort().join('|')}`

  if (!warnedFallbackKeys.has(fallbackKey)) {
    if (warnedFallbackKeys.size >= MAX_WARNED_ALIAS_FALLBACK_KEYS) {
      const oldestKey = warnedFallbackKeys.values().next().value
      if (oldestKey) {
        warnedFallbackKeys.delete(oldestKey)
      }
    }

    warnedFallbackKeys.add(fallbackKey)
    console.warn('AliasList: missing alias uuid, using fallback row key', {
      name: alias.name,
      aliasListName: alias.aliasListName,
      fallbackKey,
    })
  }

  return fallbackKey
}

export function AliasList() {
  const navigate = useNavigate()
  const { listName } = useParams<{ listName?: string }>()
  const selectedList = listName ?? null
  const warnedAliasFallbackKeysRef = useRef(new Set<string>())

  const { data: listNames = [], isLoading: listsLoading } = useQuery({
    queryKey: ['aliases', 'lists'],
    queryFn: aliasesApi.getLists,
    refetchInterval: 30_000,
  })

  const { data: aliases = [], isLoading: aliasesLoading } = useQuery({
    queryKey: ['aliases', selectedList ?? '__all__'],
    queryFn: selectedList ? () => aliasesApi.getByList(selectedList) : aliasesApi.getAll,
    staleTime: 30_000,
    refetchInterval: 30_000,
  })

  return (
    <div className="flex gap-4 h-full">
      {/* Sidebar – alias list names */}
      <aside className="w-52 shrink-0 space-y-1">
        <p className="text-xs uppercase tracking-wider text-gray-500 px-2 mb-2">Alias Lists</p>
        <button
          onClick={() => navigate('/aliases')}
          className={`w-full text-left px-3 py-2 rounded text-sm transition-colors ${
            selectedList === null
              ? 'bg-blue-700 text-white'
              : 'text-gray-300 hover:bg-gray-800'
          }`}
        >
          All Aliases
        </button>
        {listsLoading && <p className="text-xs text-gray-500 px-3">Loading…</p>}
        {listNames.map(name => (
          <button
            key={name}
            onClick={() => navigate(`/aliases/${encodeURIComponent(name)}`)}
            className={`w-full text-left px-3 py-2 rounded text-sm transition-colors ${
              selectedList === name
                ? 'bg-blue-700 text-white'
                : 'text-gray-300 hover:bg-gray-800'
            }`}
          >
            {name}
          </button>
        ))}
      </aside>

      {/* Main table */}
      <div className="flex-1 space-y-4 min-w-0">
        <div className="flex items-center justify-between">
          <h1 className="text-xl font-bold text-white">
            {selectedList ?? 'All Aliases'}
          </h1>
          <span className="text-sm text-gray-400">{aliases.length} aliases</span>
        </div>

        {aliasesLoading ? (
          <p className="text-gray-400">Loading…</p>
        ) : (
          <div className="overflow-x-auto rounded-lg border border-gray-800">
            <table className="w-full text-sm">
              <thead className="bg-gray-900 text-gray-400 uppercase text-xs tracking-wide">
                <tr>
                  <th className="px-4 py-3 text-left">Name</th>
                  <th className="px-4 py-3 text-left">Group</th>
                  <th className="px-4 py-3 text-left">List</th>
                  <th className="px-4 py-3 text-left">Identifiers</th>
                  <th className="px-4 py-3 text-left">Priority</th>
                  <th className="px-4 py-3 text-left">Rec</th>
                  <th className="px-4 py-3 text-left">Stream</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-800">
                {aliases.map(alias => (
                  <AliasRow
                    key={getAliasRowKey(alias, warnedAliasFallbackKeysRef.current)}
                    alias={alias}
                  />
                ))}
                {aliases.length === 0 && (
                  <tr>
                    <td colSpan={7} className="px-4 py-8 text-center text-gray-500">
                      No aliases found
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  )
}

function AliasRow({ alias }: { alias: AliasDTO }) {
  const colorStyle = alias.colorHex && COLOR_HEX_RE.test(alias.colorHex)
    ? { borderLeft: `4px solid ${alias.colorHex}` }
    : {}
  const identifiers = alias.identifiers ?? []
  const visibleIdentifiers = identifiers.slice(0, 5)
  const identifierBadges = (() => {
    const identifierOccurrences = new Map<string, number>()
    return visibleIdentifiers.map(id => {
      const label = formatIdentifier(id)
      const occurrence = (identifierOccurrences.get(label) ?? 0) + 1
      identifierOccurrences.set(label, occurrence)

      return {
        label,
        key: occurrence === 1 ? label : `${label}:${occurrence}`,
      }
    })
  })()

  return (
    <tr className="bg-gray-950 hover:bg-gray-900 transition-colors" style={colorStyle}>
      <td className="px-4 py-2 text-white font-medium">{alias.name || '—'}</td>
      <td className="px-4 py-2 text-gray-400">{alias.group || '—'}</td>
      <td className="px-4 py-2 text-gray-400">{alias.aliasListName || '—'}</td>
      <td className="px-4 py-2 text-gray-400 max-w-xs">
        <div className="flex flex-wrap gap-1">
          {identifierBadges.map(({ label, key }) => (
            <span key={key} className="inline-block bg-gray-800 rounded px-1.5 py-0.5 text-xs text-gray-300">
              {label}
            </span>
          ))}
          {identifiers.length > 5 && (
            <span className="inline-block bg-gray-800 rounded px-1.5 py-0.5 text-xs text-gray-500">
              +{identifiers.length - 5}
            </span>
          )}
        </div>
      </td>
      <td className="px-4 py-2 text-gray-400">{alias.priority}</td>
      <td className="px-4 py-2">
        {alias.recordable
          ? <span className="text-green-400 text-xs">YES</span>
          : <span className="text-gray-600 text-xs">no</span>}
      </td>
      <td className="px-4 py-2">
        {alias.streamable
          ? <span className="text-blue-400 text-xs">YES</span>
          : <span className="text-gray-600 text-xs">no</span>}
      </td>
    </tr>
  )
}
