import { describe, expect, it } from 'vitest'
import { cloneDirtyValue, serializeDirtyValue } from './settingsDirty'

describe('settingsDirty', () => {
  it('serializes semantically identical objects with different key order the same way', () => {
    const left = {
      directories: { recordings: '/tmp/recordings', logs: '/tmp/logs' },
      enabled: true,
    }

    const right = {
      enabled: true,
      directories: { logs: '/tmp/logs', recordings: '/tmp/recordings' },
    }

    expect(serializeDirtyValue(left)).toBe(serializeDirtyValue(right))
  })

  it('preserves array ordering so real list edits still mark the form dirty', () => {
    const left = { values: ['alpha', 'beta'] }
    const right = { values: ['beta', 'alpha'] }

    expect(serializeDirtyValue(left)).not.toBe(serializeDirtyValue(right))
  })

  it('deep clones nested settings values before mutation', () => {
    const source = {
      directories: { recordings: '/tmp/recordings' },
      formats: ['mp3'],
    }

    const clone = cloneDirtyValue(source)
    clone.directories.recordings = '/srv/recordings'
    clone.formats.push('wav')

    expect(source).toEqual({
      directories: { recordings: '/tmp/recordings' },
      formats: ['mp3'],
    })
  })
})