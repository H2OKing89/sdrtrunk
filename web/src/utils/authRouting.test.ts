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

  it('falls back to dashboard when redirect is missing or blank', () => {
    expect(resolveAuthenticatedRedirectTarget('')).toBe('/dashboard')
    expect(resolveAuthenticatedRedirectTarget('?redirect=')).toBe('/dashboard')
    expect(resolveAuthenticatedRedirectTarget('?tab=activity')).toBe('/dashboard')
  })

  it('sanitizes non-path redirect schemes', () => {
    expect(resolveAuthenticatedRedirectTarget('?redirect=javascript%3Aalert(1)')).toBe('/dashboard')
    expect(resolveAuthenticatedRedirectTarget('?redirect=data%3Atext%2Fhtml%2Cboom')).toBe('/dashboard')
  })

  it('sanitizes backslash-based redirect bypass attempts', () => {
    expect(resolveAuthenticatedRedirectTarget('?redirect=%2F%5C%5Cevil.example')).toBe('/dashboard')
    expect(resolveAuthenticatedRedirectTarget('?redirect=%255C%255Cevil.example')).toBe('/dashboard')
  })

  it('sanitizes double-encoded hostile redirect targets', () => {
    expect(resolveAuthenticatedRedirectTarget('?redirect=%252F%252Fevil.example')).toBe('/dashboard')
  })

  it('allows safe authenticated redirect targets', () => {
    expect(resolveAuthenticatedRedirectTarget('?redirect=%2Fmonitoring%2Fevents')).toBe('/monitoring/events')
  })

  it('preserves valid encoded internal redirect targets', () => {
    expect(resolveAuthenticatedRedirectTarget('?redirect=%2Fmonitoring%2Fspace%20name%2F%E2%9C%93')).toBe('/monitoring/space name/✓')
  })
})