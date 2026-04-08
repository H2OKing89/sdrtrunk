import { useEffect, useRef, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { apiClient, recordingsApi, RecordingDTO } from '../api/client'
import { ConfirmationModal } from '../components/common/ConfirmationModal'
import { useStompSubscription } from '../hooks/useStompSubscription'
import { mergeRecordingList } from '../utils/recordings'

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KiB`
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MiB`
  return `${(bytes / (1024 * 1024 * 1024)).toFixed(1)} GiB`
}

function formatDate(ms: number): string {
  return new Date(ms).toLocaleString()
}

export function RecordingList() {
  const queryClient = useQueryClient()
  const [playingFile, setPlayingFile] = useState<string | null>(null)
  const [audioSrc, setAudioSrc] = useState<string | null>(null)
  const [audioError, setAudioError] = useState<string | null>(null)
  const [deleteConfirm, setDeleteConfirm] = useState<{
    fileName: string
    trigger: HTMLButtonElement | null
  } | null>(null)

  const { data: recordings = [], isLoading, error } = useQuery({
    queryKey: ['recordings'],
    queryFn: recordingsApi.getAll,
    refetchInterval: 15_000,
  })

  const deleteMutation = useMutation({
    mutationFn: (fileName: string) => recordingsApi.delete(fileName),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['recordings'] })
      setDeleteConfirm(null)
    },
  })

  useStompSubscription('/topic/recordings', msg => {
    try {
      const recording: RecordingDTO = JSON.parse(msg.body)
      queryClient.setQueryData<RecordingDTO[]>(['recordings'], existing => mergeRecordingList(existing, recording))
    } catch (err: unknown) {
      console.warn('RecordingList: malformed STOMP message on /topic/recordings:', msg.body, err)
    }
  })

  // Fetch audio as an authenticated blob so the Bearer token is included.
  // A plain <audio src> URL would be rejected with 401 when auth is enabled.
  useEffect(() => {
    if (!playingFile) {
      setAudioSrc(null)
      return
    }
    let objectUrl: string | null = null
    let cancelled = false
    apiClient
      .get<Blob>(`/recordings/${encodeURIComponent(playingFile)}`, { responseType: 'blob' })
      .then(response => {
        if (!cancelled) {
          setAudioError(null)
          objectUrl = URL.createObjectURL(response.data)
          setAudioSrc(objectUrl)
        }
      })
      .catch(() => {
        if (!cancelled) {
          setPlayingFile(null)
          setAudioError(`Failed to load audio playback for ${playingFile}`)
        }
      })
    return () => {
      cancelled = true
      if (objectUrl) URL.revokeObjectURL(objectUrl)
      setAudioSrc(null)
    }
  }, [playingFile])

  function closeDeleteModal() {
    deleteMutation.reset()
    setDeleteConfirm(null)
  }

  function openDeleteModal(fileName: string, trigger: HTMLButtonElement | null) {
    setDeleteConfirm({ fileName, trigger })
  }

  const audioFiles = recordings.filter(r =>
    r.fileName.toLowerCase().endsWith('.mp3') || r.fileName.toLowerCase().endsWith('.wav')
  )
  const bitsFiles = recordings.filter(r => r.fileName.toLowerCase().endsWith('.bits'))

  if (isLoading) return <p className="text-gray-400">Loading recordings…</p>
  if (error) return <p className="text-red-400">Failed to load recordings</p>

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold text-white">Recordings</h1>
        <a
          href="/recordings/viewer"
          className="text-sm text-blue-400 hover:text-blue-300 underline"
        >
          Open Binary Viewer →
        </a>
      </div>

      {recordings.length === 0 && (
        <p className="text-gray-500 text-sm">No recordings found in the recordings directory.</p>
      )}

      {audioFiles.length > 0 && (
        <section>
          <h2 className="text-sm font-semibold text-gray-400 uppercase tracking-wide mb-3">
            Audio ({audioFiles.length})
          </h2>
          <div className="bg-gray-900 rounded-lg border border-gray-800 overflow-hidden">
            <table className="w-full text-sm">
              <thead>
                <tr className="border-b border-gray-800 text-gray-500 text-xs uppercase">
                  <th className="px-4 py-2 text-left">File name</th>
                  <th className="px-4 py-2 text-right">Size</th>
                  <th className="px-4 py-2 text-right">Modified</th>
                  <th className="px-4 py-2 text-center">Actions</th>
                </tr>
              </thead>
              <tbody>
                {audioFiles.map(rec => (
                  <RecordingRow
                    key={rec.fileName}
                    rec={rec}
                    isPlaying={playingFile === rec.fileName}
                    onPlay={() => {
                      setAudioError(null)
                      setPlayingFile(playingFile === rec.fileName ? null : rec.fileName)
                    }}
                    onDelete={(trigger) => openDeleteModal(rec.fileName, trigger)}
                  />
                ))}
              </tbody>
            </table>
          </div>
          {playingFile && (
            <div className="mt-3 bg-gray-900 border border-gray-800 rounded-lg p-3">
              <p className="text-xs text-gray-500 mb-2">Playing: {playingFile}</p>
              {audioSrc ? (
                <audio
                  key={playingFile}
                  src={audioSrc}
                  controls
                  autoPlay
                  className="w-full"
                  onEnded={() => setPlayingFile(null)}
                  onError={() => {
                    setPlayingFile(null)
                    setAudioError(`Failed to load audio playback for ${playingFile}`)
                  }}
                />
              ) : (
                <p className="text-xs text-gray-500">Loading…</p>
              )}
            </div>
          )}
          {audioError && <p className="mt-2 text-xs text-red-400">{audioError}</p>}
        </section>
      )}

      {bitsFiles.length > 0 && (
        <section>
          <h2 className="text-sm font-semibold text-gray-400 uppercase tracking-wide mb-3">
            Binary (.bits) ({bitsFiles.length})
          </h2>
          <div className="bg-gray-900 rounded-lg border border-gray-800 overflow-hidden">
            <table className="w-full text-sm">
              <thead>
                <tr className="border-b border-gray-800 text-gray-500 text-xs uppercase">
                  <th className="px-4 py-2 text-left">File name</th>
                  <th className="px-4 py-2 text-right">Size</th>
                  <th className="px-4 py-2 text-right">Modified</th>
                  <th className="px-4 py-2 text-center">Actions</th>
                </tr>
              </thead>
              <tbody>
                {bitsFiles.map(rec => (
                  <RecordingRow
                    key={rec.fileName}
                    rec={rec}
                    isPlaying={false}
                    onPlay={null}
                    onDelete={(trigger) => openDeleteModal(rec.fileName, trigger)}
                  />
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {/* Delete confirmation modal */}
      {deleteConfirm && (
        <ConfirmationModal
          title="Delete recording?"
          description={deleteConfirm.fileName}
          confirmBusy={deleteMutation.isPending}
          errorMessage={deleteMutation.isError ? 'Failed to delete recording' : null}
          restoreFocusTo={deleteConfirm.trigger}
          onConfirm={() => deleteMutation.mutate(deleteConfirm.fileName)}
          onCancel={closeDeleteModal}
        />
      )}
    </div>
  )
}

function RecordingRow({
  rec,
  isPlaying,
  onPlay,
  onDelete,
}: {
  rec: RecordingDTO
  isPlaying: boolean
  onPlay: (() => void) | null
  onDelete: (trigger: HTMLButtonElement | null) => void
}) {
  const [isDownloading, setIsDownloading] = useState(false)
  const [downloadError, setDownloadError] = useState<string | null>(null)
  const isAliveRef = useRef(true)

  useEffect(() => {
    return () => {
      isAliveRef.current = false
    }
  }, [])

  async function handleDownload() {
    setIsDownloading(true)
    setDownloadError(null)
    try {
      await recordingsApi.download(rec.fileName)
    } catch (error) {
      console.error('RecordingList: download failed', error)
      if (isAliveRef.current) {
        setDownloadError('Download failed')
      }
    } finally {
      if (isAliveRef.current) {
        setIsDownloading(false)
      }
    }
  }

  return (
    <tr className="border-b border-gray-800 last:border-0 hover:bg-gray-800/50 text-gray-300">
      <td className="px-4 py-2 font-mono text-xs break-all">{rec.fileName}</td>
      <td className="px-4 py-2 text-right whitespace-nowrap text-gray-400">
        {formatBytes(rec.sizeBytes)}
      </td>
      <td className="px-4 py-2 text-right whitespace-nowrap text-gray-400 text-xs">
        {formatDate(rec.lastModifiedMs)}
      </td>
      <td className="px-4 py-2">
        <div className="flex items-center justify-center gap-2">
          {onPlay && (
            <button
              onClick={onPlay}
              className={`px-2 py-1 rounded text-xs font-medium ${
                isPlaying
                  ? 'bg-yellow-600 hover:bg-yellow-500 text-white'
                  : 'bg-green-700 hover:bg-green-600 text-white'
              }`}
            >
              {isPlaying ? 'Stop' : 'Play'}
            </button>
          )}
          <button
            onClick={handleDownload}
            disabled={isDownloading}
            className="px-2 py-1 bg-blue-700 hover:bg-blue-600 disabled:opacity-50 text-white rounded text-xs font-medium"
          >
            {isDownloading ? 'Downloading…' : 'Download'}
          </button>
          <button
            onClick={(event) => onDelete(event.currentTarget)}
            className="px-2 py-1 bg-red-800 hover:bg-red-700 text-white rounded text-xs font-medium"
          >
            Delete
          </button>
        </div>
        {downloadError && <p className="text-red-400 text-xs mt-1 text-center">{downloadError}</p>}
      </td>
    </tr>
  )
}
