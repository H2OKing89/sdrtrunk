/**
 * Encodes a string to a UTF-8-safe base64 string.
 * Uses TextEncoder so multi-byte characters (e.g. non-ASCII passwords) are
 * correctly encoded rather than the Latin-1-only btoa() built-in.
 */
export function utf8ToBase64(str: string): string {
  const encoded = new TextEncoder().encode(str)
  const binary = Array.from(encoded, (byte) => String.fromCharCode(byte)).join('')
  return btoa(binary)
}
