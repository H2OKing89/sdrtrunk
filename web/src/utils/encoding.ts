/**
 * Encodes a string to a UTF-8-safe base64 string.
 * Uses TextEncoder so multi-byte characters (e.g. non-ASCII passwords) are
 * correctly encoded rather than the Latin-1-only btoa() built-in.
 */
declare global {
  interface Uint8Array {
    toBase64(): string
  }
}

export function utf8ToBase64(str: string): string {
  return new TextEncoder().encode(str).toBase64()
}
