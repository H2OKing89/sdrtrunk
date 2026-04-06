import { useMemo, useState, useRef } from 'react'
import { useMutation } from '@tanstack/react-query'
import { getApiErrorMessage, recordingsApi, type DecodedMessageDTO } from '../api/client'

const PROTOCOLS = ['P25P1', 'P25P2', 'DMR'] as const
const DISPLAY_LIMIT = 1_000
type Protocol = typeof PROTOCOLS[number]

function buildStableMessages(messages: DecodedMessageDTO[]) {
  const seen = new Map<string, number>()

  return messages.map(message => {
    const keyParts = [
      message.protocol,
      Number.isFinite(message.timestampMs) ? message.timestampMs : 'na',
      message.valid,
      message.summary,
    ] as const
    const baseKey = JSON.stringify(keyParts)
    const occurrence = (seen.get(baseKey) ?? 0) + 1
    seen.set(baseKey, occurrence)

    return {
      ...message,
      stableKey: occurrence === 1 ? baseKey : JSON.stringify([...keyParts, occurrence]),
    }
  })
}

function formatMessageTimestamp(timestampMs: number) {
  if (!Number.isFinite(timestampMs)) {
    return '—'
  }

  const timestamp = new Date(timestampMs)
  const hours = String(timestamp.getUTCHours()).padStart(2, '0')
  const minutes = String(timestamp.getUTCMinutes()).padStart(2, '0')
  const seconds = String(timestamp.getUTCSeconds()).padStart(2, '0')
  const millis = String(timestamp.getUTCMilliseconds()).padStart(3, '0')
  return `${hours}:${minutes}:${seconds}.${millis}`
}

export function MessageRecordingViewer() {
  const [protocol, setProtocol] = useState<Protocol>('P25P1')
  const [filter, setFilter] = useState('')
  const [dragOver, setDragOver] = useState(false)
  const [fileError, setFileError] = useState<string | null>(null)
  const fileInputRef = useRef<HTMLInputElement>(null)

  const decodeMutation = useMutation({
    mutationFn: ({ file, proto }: { file: File; proto: string }) =>
      recordingsApi.decode(file, proto),
  })

  function resetFileInput() {
    if (fileInputRef.current) {
      fileInputRef.current.value = ''
    }
  }

  function handleFiles(files: FileList | null) {
    if (!files || files.length === 0) return
    const file = files[0]
    if (!file.name.toLowerCase().endsWith('.bits')) {
      resetFileInput()
      setFileError('Only .bits files are accepted')
      decodeMutation.reset()
      return
    }
    const MAX_FILE_SIZE = 10 * 1024 * 1024
    if (file.size > MAX_FILE_SIZE) {
      resetFileInput()
      decodeMutation.reset()
      setFileError('File is too large; max 10 MB')
      return
    }
    resetFileInput()
    setFileError(null)
    decodeMutation.mutate({ file, proto: protocol })
  }

  function handleDropZoneKeyDown(event: React.KeyboardEvent<HTMLDivElement>) {
    if (event.key !== 'Enter' && event.key !== ' ') {
      return
    }

    event.preventDefault()
    fileInputRef.current?.click()
  }

  const messages = useMemo(
    () => buildStableMessages(decodeMutation.data ?? []),
    [decodeMutation.data],
  )
  const filteredMessages = useMemo(() => {
    const normalizedFilter = filter.trim().toLowerCase()
    if (!normalizedFilter) {
      return messages
    }

    return messages.filter(message =>
      message.summary.toLowerCase().includes(normalizedFilter)
      || message.protocol.toLowerCase().includes(normalizedFilter),
    )
  }, [messages, filter])

  return (
    <div className="space-y-6">
      <h1 className="text-xl font-bold text-white">Binary Recording Viewer</h1>

      {/* Protocol selector */}
      <div className="bg-gray-900 border border-gray-800 rounded-lg p-4 space-y-3">
        <p className="text-sm font-medium text-gray-300">Protocol</p>
        <div className="flex gap-4">
          {PROTOCOLS.map(p => (
            <label key={p} className="flex items-center gap-2 cursor-pointer">
              <input
                type="radio"
                name="protocol"
                value={p}
                checked={protocol === p}
                onChange={() => setProtocol(p)}
                className="accent-blue-500"
              />
              <span className="text-sm text-gray-300">{p}</span>
            </label>
          ))}
        </div>
      </div>

      {/* Drop zone */}
      <div
        role="button"
        tabIndex={0}
        aria-label={`Select a ${protocol} .bits recording to decode`}
        onClick={() => fileInputRef.current?.click()}
        onKeyDown={handleDropZoneKeyDown}
        onDragOver={e => { e.preventDefault(); setDragOver(true) }}
        onDragLeave={() => setDragOver(false)}
        onDrop={e => {
          e.preventDefault()
          setDragOver(false)
          handleFiles(e.dataTransfer.files)
        }}
        className={`
          border-2 border-dashed rounded-lg p-10 text-center cursor-pointer transition-colors
          ${dragOver ? 'border-blue-400 bg-blue-900/20' : 'border-gray-700 hover:border-gray-500'}
        `}
      >
        <p className="text-gray-400">
          {decodeMutation.isPending
            ? 'Decoding…'
            : 'Drop a .bits file here, or click to select'}
        </p>
        <p className="text-gray-600 text-xs mt-1">Protocol: {protocol}</p>
        <input
          ref={fileInputRef}
          type="file"
          accept=".bits"
          className="hidden"
          onChange={e => handleFiles(e.target.files)}
        />
      </div>

      {fileError && (
        <p className="text-red-400 text-sm">{fileError}</p>
      )}

      {decodeMutation.isError && (
        <p className="text-red-400 text-sm">
          Failed to decode file.{' '}
          {getApiErrorMessage(decodeMutation.error, 'Unknown error')}
        </p>
      )}

      {/* Results */}
      {decodeMutation.isSuccess && messages.length === 0 && (
        <div className="rounded-lg border border-gray-800 bg-gray-900/80 p-8 text-center">
          <p className="text-base font-medium text-white">No messages decoded</p>
          <p className="mt-2 text-sm text-gray-400">
            Try a different protocol selection or confirm that the recording contains decodable traffic.
          </p>
        </div>
      )}

      {messages.length > 0 && (
        <div className="space-y-3">
          <div className="flex items-center gap-4">
            <p className="text-sm text-gray-400">
              {messages.length} messages decoded
              {filteredMessages.length !== messages.length && ` (${filteredMessages.length} shown)`}
            </p>
            <input
              type="text"
              value={filter}
              onChange={e => setFilter(e.target.value)}
              aria-label="Filter messages"
              title="Matches message summary and protocol fields"
              placeholder="Filter messages (summary or protocol)…"
              className="flex-1 max-w-xs bg-gray-800 border border-gray-700 text-gray-200 text-sm rounded px-3 py-1.5 focus:outline-none focus:border-blue-500"
            />
          </div>

          {filteredMessages.length > DISPLAY_LIMIT && (
            <p className="text-sm text-yellow-400">
              Showing first {DISPLAY_LIMIT.toLocaleString()} of {filteredMessages.length.toLocaleString()} messages. Refine your filter to see more.
            </p>
          )}
          <div className="bg-gray-900 border border-gray-800 rounded-lg overflow-auto max-h-[60vh]">
            <table className="w-full text-xs font-mono">
              <thead className="sticky top-0 bg-gray-900 border-b border-gray-800">
                <tr className="text-gray-500 uppercase text-left">
                  <th className="px-3 py-2 w-6">✓</th>
                  <th className="px-3 py-2 w-32">Timestamp</th>
                  <th className="px-3 py-2 w-16">Protocol</th>
                  <th className="px-3 py-2">Message</th>
                </tr>
              </thead>
              <tbody>
                {filteredMessages.slice(0, DISPLAY_LIMIT).map((msg) => (
                  <tr
                    key={msg.stableKey}
                    className={`border-b border-gray-800 last:border-0 ${
                      msg.valid ? 'text-gray-300' : 'text-gray-600'
                    }`}
                  >
                    <td className="px-3 py-1">
                      <span className={msg.valid ? 'text-green-400' : 'text-red-600'}>
                        {msg.valid ? '✓' : '✗'}
                      </span>
                    </td>
                    <td className="px-3 py-1 whitespace-nowrap text-gray-500">
                      {formatMessageTimestamp(msg.timestampMs)}
                    </td>
                    <td className="px-3 py-1 whitespace-nowrap text-blue-400">
                      {msg.protocol}
                    </td>
                    <td className="px-3 py-1 break-all">{msg.summary}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  )
}
