import { describe, expect, it } from 'vitest'
import { deepEqual } from './deepEqual'

describe('deepEqual', () => {
  it('treats matching nested JSON-like objects as equal', () => {
    expect(deepEqual(
      { name: 'alpha', nested: { values: [1, 2, { enabled: true }] } },
      { name: 'alpha', nested: { values: [1, 2, { enabled: true }] } },
    )).toBe(true)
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