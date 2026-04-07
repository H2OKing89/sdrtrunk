// This comparator is intentionally limited to acyclic JSON-like structures used by form state
// and DTO-like objects in the web console. It does not treat Map or Set values as equal.
export function deepEqual(a: unknown, b: unknown, maxDepth = 20, currentDepth = 0): boolean {
  if (currentDepth >= maxDepth) {
    return false
  }

  if (Object.is(a, b)) {
    return true
  }

  if (typeof a !== typeof b) {
    return false
  }

  if (a == null || b == null) {
    return false
  }

  if (a instanceof Date || b instanceof Date) {
    return a instanceof Date && b instanceof Date && a.valueOf() === b.valueOf()
  }

  if (a instanceof RegExp || b instanceof RegExp) {
    return a instanceof RegExp
      && b instanceof RegExp
      && a.source === b.source
      && a.flags === b.flags
  }

  if (a instanceof Map || b instanceof Map || a instanceof Set || b instanceof Set) {
    return false
  }

  if (Array.isArray(a) || Array.isArray(b)) {
    if (!Array.isArray(a) || !Array.isArray(b) || a.length !== b.length) {
      return false
    }

    for (let index = 0; index < a.length; index += 1) {
      if (!deepEqual(a[index], b[index], maxDepth, currentDepth + 1)) {
        return false
      }
    }

    return true
  }

  if (typeof a === 'object') {
    const aRecord = a as Record<string, unknown>
    const bRecord = b as Record<string, unknown>

    const keysA = Object.keys(aRecord)
    const keysB = Object.keys(bRecord)

    if (keysA.length !== keysB.length) {
      return false
    }

    for (const key of keysA) {
      if (!Object.prototype.hasOwnProperty.call(bRecord, key)) {
        return false
      }

      if (!deepEqual(aRecord[key], bRecord[key], maxDepth, currentDepth + 1)) {
        return false
      }
    }

    return true
  }

  return false
}