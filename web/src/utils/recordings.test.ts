import { describe, expect, it } from 'vitest'
import type { RecordingDTO } from '../api/client'
import { mergeRecordingList } from './recordings'

describe('mergeRecordingList', () => {
  it('prepends a newly discovered recording and keeps newest-first ordering', () => {
    const existing: RecordingDTO[] = [
      { fileName: 'older.mp3', sizeBytes: 128, lastModifiedMs: 1_000 },
      { fileName: 'oldest.mp3', sizeBytes: 64, lastModifiedMs: 500 },
    ]

    const merged = mergeRecordingList(existing, { fileName: 'new.mp3', sizeBytes: 256, lastModifiedMs: 2_000 })

    expect(merged.map(recording => recording.fileName)).toEqual(['new.mp3', 'older.mp3', 'oldest.mp3'])
  })

  it('handles an empty existing list by inserting the new entry', () => {
    const merged = mergeRecordingList([], { fileName: 'first.mp3', sizeBytes: 100, lastModifiedMs: 1_000 })

    expect(merged).toHaveLength(1)
    expect(merged[0].fileName).toBe('first.mp3')
  })

  it('replaces an existing recording entry when the file name already exists', () => {
    const existing: RecordingDTO[] = [
      { fileName: 'existing.mp3', sizeBytes: 128, lastModifiedMs: 1_000 },
      { fileName: 'other.mp3', sizeBytes: 64, lastModifiedMs: 500 },
    ]

    const merged = mergeRecordingList(existing, { fileName: 'existing.mp3', sizeBytes: 512, lastModifiedMs: 3_000 })

    expect(merged).toEqual([
      { fileName: 'existing.mp3', sizeBytes: 512, lastModifiedMs: 3_000 },
      { fileName: 'other.mp3', sizeBytes: 64, lastModifiedMs: 500 },
    ])
  })

  it('ignores malformed incoming payloads without a file name', () => {
    const existing: RecordingDTO[] = [
      { fileName: 'existing.mp3', sizeBytes: 128, lastModifiedMs: 1_000 },
    ]

    expect(mergeRecordingList(existing, { sizeBytes: 512, lastModifiedMs: 3_000 } as RecordingDTO)).toEqual(existing)
  })
})