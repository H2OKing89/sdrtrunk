export function sanitizeRedirectPath(path: string | null): string {
  if (!path) {
    return '/dashboard'
  }

  const trimmed = path.trim()
  const lower = trimmed.toLowerCase()

  if (
    !trimmed.startsWith('/')
    || trimmed.startsWith('//')
    || trimmed.includes('\\')
    || lower.includes('%5c')
    || lower.includes('%255c')
  ) {
    return '/dashboard'
  }

  try {
    const decoded = decodeURIComponent(trimmed)
    const decodedLower = decoded.toLowerCase()
    if (!decoded.startsWith('/') || decoded.startsWith('//') || decoded.includes('\\') || decodedLower.includes('%5c')) {
      return '/dashboard'
    }
  } catch {
    return '/dashboard'
  }

  return trimmed
}