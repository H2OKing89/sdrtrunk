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
  ) {
    return '/dashboard'
  }

  try {
    const decoded = decodeURIComponent(trimmed)
    if (!decoded.startsWith('/') || decoded.startsWith('//') || decoded.includes('\\')) {
      return '/dashboard'
    }
  } catch {
    return '/dashboard'
  }

  return trimmed
}