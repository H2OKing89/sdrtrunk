import { useEffect, useRef, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { recordingsApi, RecordingDTO } from '../api/client'

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
  return `${(bytes / (1024 * 1024 * 1024)).toFixed(1)} GB`
}

function formatDate(ms: number): string {
  return new Date(ms).toLocaleString()
}

export function RecordingList() {
  const queryClient = useQueryClient()
  const [playingFile, setPlayingFile] = useState<string | null>(null)
  const [audioError, setAudioError] = useState<string | null>(null)
  const [deleteConfirm, setDeleteConfirm] = useState<string | null>(null)
  const deleteButtonRef = useRef<HTMLButtonElement | null>(null)
  const cancelButtonRef = useRef<HTMLButtonElement | null>(null)
  const lastFocusedElementRef = useRef<HTMLElement | null>(null)

  const { data: recordings = [], isLoading, error } = useQuery({
    queryKey: ['recordings'],
    queryFn: recordingsApi.getAll,
    refetchInterval: 15_000,
  })

  const deleteMutation = useMutation({
    mutationFn: (fileName: string) => recordingsApi.delete(fileName),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['recordings'] })
      setDeleteConfirm(null)
    },
  })

  function closeDeleteModal() {
    deleteMutation.reset()
    setDeleteConfirm(null)
  }

  function openDeleteModal(fileName: string, trigger: HTMLButtonElement | null) {
    lastFocusedElementRef.current = trigger
    setDeleteConfirm(fileName)
  }

  function handleModalKeyDown(event: React.KeyboardEvent<HTMLDivElement>) {
    if (event.key === 'Escape') {
      event.preventDefault()
      event.stopPropagation()
      closeDeleteModal()
      return
    }

    if (event.key !== 'Tab' || !deleteButtonRef.current || !cancelButtonRef.current) {
      return
    }

    const activeElement = document.activeElement
    if (event.shiftKey && activeElement === deleteButtonRef.current) {
      event.preventDefault()
      cancelButtonRef.current.focus()
    } else if (!event.shiftKey && activeElement === cancelButtonRef.current) {
      event.preventDefault()
      deleteButtonRef.current.focus()
    }
  }

  useEffect(() => {
    if (deleteConfirm) {
      cancelButtonRef.current?.focus()
      return
    }

    lastFocusedElementRef.current?.focus()
    lastFocusedElementRef.current = null
  }, [deleteConfirm])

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
              <audio
                key={playingFile}
                src={recordingsApi.downloadUrl(playingFile)}
                controls
                autoPlay
                className="w-full"
                onEnded={() => setPlayingFile(null)}
                onError={() => {
                  setPlayingFile(null)
                  setAudioError(`Failed to load audio playback for ${playingFile}`)
                }}
              />
              {audioError && <p className="mt-2 text-xs text-red-400">{audioError}</p>}
            </div>
          )}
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
        <div className="fixed inset-0 bg-black/60 flex items-center justify-center z-50">
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="delete-recording-title"
            tabIndex={-1}
            onKeyDown={handleModalKeyDown}
            className="bg-gray-900 border border-gray-700 rounded-lg p-6 max-w-sm w-full mx-4"
          >
            <p id="delete-recording-title" className="text-white mb-1">Delete recording?</p>
            <p className="text-gray-400 text-sm mb-4 break-all">{deleteConfirm}</p>
            <div className="flex gap-3">
              <button
                ref={deleteButtonRef}
                onClick={() => deleteMutation.mutate(deleteConfirm)}
                disabled={deleteMutation.isPending}
                className="flex-1 py-2 bg-red-600 hover:bg-red-500 disabled:opacity-50 text-white rounded-md text-sm font-medium"
              >
                {deleteMutation.isPending ? 'Deleting…' : 'Delete'}
              </button>
              <button
                ref={cancelButtonRef}
                onClick={closeDeleteModal}
                disabled={deleteMutation.isPending}
                className="flex-1 py-2 bg-gray-700 hover:bg-gray-600 text-white rounded-md text-sm font-medium"
              >
                Cancel
              </button>
            </div>
            {deleteMutation.isError && (
              <p className="text-red-400 text-xs mt-2">Failed to delete recording</p>
            )}
          </div>
        </div>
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

  async function handleDownload() {
    setIsDownloading(true)
    setDownloadError(null)
    try {
      await recordingsApi.download(rec.fileName)
    } catch {
      setDownloadError('Download failed')
    } finally {
      setIsDownloading(false)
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
