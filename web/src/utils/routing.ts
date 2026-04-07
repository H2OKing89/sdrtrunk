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
    let normalized = trimmed

    for (let index = 0; index < 5; index += 1) {
      const decoded = decodeURIComponent(normalized)
      if (decoded === normalized) {
        break
      }
      normalized = decoded
    }

    const normalizedLower = normalized.toLowerCase()
    if (
      !normalized.startsWith('/')
      || normalized.startsWith('//')
      || normalized.includes('\\')
      || normalized.includes('%')
      || normalizedLower.includes('%5c')
    ) {
      return '/dashboard'
    }

    return normalized
  } catch {
    return '/dashboard'
  }
}