import { describe, expect, it } from 'vitest'
import { deepEqual } from './deepEqual'

describe('deepEqual', () => {
  it('treats matching nested JSON-like objects as equal', () => {
    expect(deepEqual(
      { name: 'alpha', nested: { values: [1, 2, { enabled: true }] } },
      { name: 'alpha', nested: { values: [1, 2, { enabled: true }] } },
    )).toBe(true)
  })

  it('returns true for equal primitives', () => {
    expect(deepEqual(42, 42)).toBe(true)
    expect(deepEqual('hello', 'hello')).toBe(true)
    expect(deepEqual(true, true)).toBe(true)
    expect(deepEqual(null, null)).toBe(true)
    expect(deepEqual(undefined, undefined)).toBe(true)
  })

  it('returns false for mismatched primitive types', () => {
    expect(deepEqual(1, '1')).toBe(false)
    expect(deepEqual(null, undefined)).toBe(false)
    expect(deepEqual(true, 1)).toBe(false)
  })

  it('compares Date objects by value', () => {
    const d1 = new Date('2024-01-01')
    const d2 = new Date('2024-01-01')
    const d3 = new Date('2024-01-02')
    expect(deepEqual(d1, d2)).toBe(true)
    expect(deepEqual(d1, d3)).toBe(false)
  })

  it('compares RegExp objects by source and flags', () => {
    expect(deepEqual(/abc/i, /abc/i)).toBe(true)
    expect(deepEqual(/abc/i, /abc/g)).toBe(false)
    expect(deepEqual(/abc/, /xyz/)).toBe(false)
  })

  it('detects array order changes as different', () => {
    expect(deepEqual(
      { values: ['a', 'b', 'c'] },
      { values: ['a', 'c', 'b'] },
    )).toBe(false)
  })

  it('returns false for Map and Set values', () => {
    expect(deepEqual(new Map([['name', 'alpha']]), new Map([['name', 'alpha']]))).toBe(false)
    expect(deepEqual(new Set(['alpha']), new Set(['alpha']))).toBe(false)
  })

  it('stops when max depth is exceeded', () => {
    expect(deepEqual(
      { a: { b: { c: 1 } } },
      { a: { b: { c: 1 } } },
      2,
    )).toBe(false)
  })
})