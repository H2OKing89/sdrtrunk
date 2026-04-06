import type { RecordingDTO } from '../api/client'

export function mergeRecordingList(existing: RecordingDTO[] | undefined, incoming: RecordingDTO): RecordingDTO[] {
  const next = existing ? [...existing] : []
  const existingIndex = next.findIndex(recording => recording.fileName === incoming.fileName)

  if (existingIndex >= 0) {
    next[existingIndex] = incoming
  } else {
    next.unshift(incoming)
  }

  next.sort((left, right) => right.lastModifiedMs - left.lastModifiedMs || left.fileName.localeCompare(right.fileName))
  return next
}