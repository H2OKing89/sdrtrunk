import { describe, expect, it } from 'vitest'
import { isSystemStatusDTO } from './useSystemStatus'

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

  it('rejects when a required field is undefined', () => {
    const { heapUsedMb: _removed, ...rest } = VALID_STATUS
    expect(isSystemStatusDTO(rest)).toBe(false)
  })

  it('rejects an array', () => {
    expect(isSystemStatusDTO([VALID_STATUS])).toBe(false)
  })

  it('rejects a plain number', () => {
    expect(isSystemStatusDTO(42)).toBe(false)
  })
})
