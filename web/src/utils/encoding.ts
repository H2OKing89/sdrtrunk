/**
 * Encodes a string to a UTF-8-safe base64 string.
 * Uses TextEncoder so multi-byte characters (e.g. non-ASCII passwords) are
 * correctly encoded rather than the Latin-1-only btoa() built-in.
 */
export function utf8ToBase64(str: string): string {
  return btoa(
    Array.from(new TextEncoder().encode(str), byte => String.fromCharCode(byte)).join('')
  )
}
