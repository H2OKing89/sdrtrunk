export function cloneDirtyValue<T>(value: T): T {
  if (typeof structuredClone === 'function') {
    return structuredClone(value)
  }

  return JSON.parse(JSON.stringify(value)) as T
}

function normalizeDirtyValue(
  value: unknown,
  visited = new WeakSet<object>(),
  maxDepth = 1_000,
  currentDepth = 0,
): unknown {
  if (currentDepth >= maxDepth) {
    throw new Error(`normalizeDirtyValue exceeded max depth of ${maxDepth}`)
  }

  if (Array.isArray(value)) {
    if (visited.has(value)) {
      throw new Error('normalizeDirtyValue does not support circular references')
    }

    visited.add(value)
    try {
      return value.map(item => normalizeDirtyValue(item, visited, maxDepth, currentDepth + 1))
    } finally {
      visited.delete(value)
    }
  }

  if (value && typeof value === 'object') {
    const objectValue = value as Record<string, unknown>

    if (visited.has(objectValue)) {
      throw new Error('normalizeDirtyValue does not support circular references')
    }

    visited.add(objectValue)
    try {
      return Object.keys(objectValue)
        .sort()
        .reduce<Record<string, unknown>>((normalized, key) => {
          normalized[key] = normalizeDirtyValue(objectValue[key], visited, maxDepth, currentDepth + 1)
          return normalized
        }, {})
    } finally {
      visited.delete(objectValue)
    }
  }

  return value
}

export function serializeDirtyValue(value: unknown): string | null {
  if (value == null) {
    return null
  }

  return JSON.stringify(normalizeDirtyValue(value))
}