export function cloneDirtyValue<T>(value: T): T {
  if (typeof structuredClone === 'function') {
    return structuredClone(value)
  }

  return JSON.parse(JSON.stringify(value)) as T
}

function normalizeDirtyValue(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(item => normalizeDirtyValue(item))
  }

  if (value && typeof value === 'object') {
    return Object.keys(value as Record<string, unknown>)
      .sort((left, right) => (left < right ? -1 : left > right ? 1 : 0))
      .reduce<Record<string, unknown>>((normalized, key) => {
        normalized[key] = normalizeDirtyValue((value as Record<string, unknown>)[key])
        return normalized
      }, {})
  }

  return value
}

export function serializeDirtyValue(value: unknown): string | null {
  if (value == null) {
    return null
  }

  return JSON.stringify(normalizeDirtyValue(value))
}