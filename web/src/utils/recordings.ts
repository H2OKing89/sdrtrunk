import type { RecordingDTO } from '../api/client'

function compareRecordings(left: RecordingDTO, right: RecordingDTO) {
  return right.lastModifiedMs - left.lastModifiedMs || left.fileName.localeCompare(right.fileName)
}

function findInsertIndex(recordings: RecordingDTO[], incoming: RecordingDTO) {
  let low = 0
  let high = recordings.length

  while (low < high) {
    const mid = Math.floor((low + high) / 2)
    if (compareRecordings(incoming, recordings[mid]) > 0) {
      low = mid + 1
    } else {
      high = mid
    }
  }

  return low
}

export function mergeRecordingList(existing: RecordingDTO[] | undefined, incoming: RecordingDTO): RecordingDTO[] {
  const next = existing ? [...existing] : []

  if (!incoming?.fileName) {
    return next
  }

  const existingIndex = next.findIndex(recording => recording.fileName === incoming.fileName)

  if (existingIndex >= 0) {
    next.splice(existingIndex, 1)
    next.splice(findInsertIndex(next, incoming), 0, incoming)
  } else {
    next.splice(findInsertIndex(next, incoming), 0, incoming)
  }

  return next
}