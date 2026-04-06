import { describe, expect, it } from 'vitest'

/** Copy of the guard from useSystemStatus.ts – kept in sync manually. */
function isSystemStatusDTO(obj: unknown): boolean {
  if (typeof obj !== 'object' || obj === null) return false
  const o = obj as Record<string, unknown>
  return (
    typeof o['uptimeSeconds'] === 'number' &&
    typeof o['cpuPercent'] === 'number' &&
    typeof o['heapUsedMb'] === 'number' &&
    typeof o['heapTotalMb'] === 'number' &&
    typeof o['threadCount'] === 'number' &&
    typeof o['activeChannels'] === 'number' &&
    typeof o['activeTuners'] === 'number'
  )
}

const VALID_STATUS = {
  uptimeSeconds: 3600,
  cpuPercent: 42.5,
  heapUsedMb: 512,
  heapTotalMb: 1024,
  threadCount: 8,
  activeChannels: 3,
  activeTuners: 1,
}

describe('isSystemStatusDTO', () => {
  it('accepts a complete valid status object', () => {
    expect(isSystemStatusDTO(VALID_STATUS)).toBe(true)
  })

  it('accepts an object with extra unknown fields', () => {
    expect(isSystemStatusDTO({ ...VALID_STATUS, undocumentedFuture: 'value' })).toBe(true)
  })

  it('rejects null', () => {
    expect(isSystemStatusDTO(null)).toBe(false)
  })

  it('rejects an empty object', () => {
    expect(isSystemStatusDTO({})).toBe(false)
  })

  it('rejects a partial object missing cpuPercent', () => {
    const { cpuPercent: _removed, ...rest } = VALID_STATUS
    expect(isSystemStatusDTO(rest)).toBe(false)
  })

  it('rejects when a field is a string instead of number', () => {
    expect(isSystemStatusDTO({ ...VALID_STATUS, threadCount: '8' })).toBe(false)
  })

  it('rejects when a field is null', () => {
    expect(isSystemStatusDTO({ ...VALID_STATUS, activeChannels: null })).toBe(false)
  })

  it('rejects an array', () => {
    expect(isSystemStatusDTO([VALID_STATUS])).toBe(false)
  })

  it('rejects a plain number', () => {
    expect(isSystemStatusDTO(42)).toBe(false)
  })
})
