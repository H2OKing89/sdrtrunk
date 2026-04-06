import { describe, expect, it } from 'vitest'
import { resolveAuthenticatedRedirectTarget, resolveLoginRedirectTarget } from './authRouting'

describe('authRouting', () => {
  it('preserves the attempted path for unauthenticated navigation bootstrap', () => {
    expect(resolveLoginRedirectTarget('/channels/abc', '?tab=events', '#recent')).toBe('/channels/abc?tab=events#recent')
  })

  it('falls back to dashboard when the attempted path is the login route itself', () => {
    expect(resolveLoginRedirectTarget('/login')).toBe('/dashboard')
  })

  it('sanitizes hostile authenticated redirect targets', () => {
    expect(resolveAuthenticatedRedirectTarget('?redirect=%2F%2Fevil.example')).toBe('/dashboard')
  })

  it('allows safe authenticated redirect targets', () => {
    expect(resolveAuthenticatedRedirectTarget('?redirect=%2Fmonitoring%2Fevents')).toBe('/monitoring/events')
  })
})