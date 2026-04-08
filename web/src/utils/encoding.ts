/**
 * Encodes a string to a UTF-8-safe base64 string.
 * Uses TextEncoder so multi-byte characters (e.g. non-ASCII passwords) are
 * correctly encoded rather than the Latin-1-only btoa() built-in.
 */
declare global {
  interface Uint8Array {
    toBase64?: (options?: {
      alphabet?: 'base64' | 'base64url'
      omitPadding?: boolean
    }) => string
  }
}

export function utf8ToBase64(str: string): string {
  const bytes = new TextEncoder().encode(str)
  const nativeToBase64 = bytes.toBase64

  if (typeof nativeToBase64 === 'function') {
    return nativeToBase64.call(bytes)
  }

  const maybeBuffer = (globalThis as { Buffer?: { from: (data: Uint8Array) => { toString: (encoding: string) => string } } }).Buffer
  if (maybeBuffer) {
    return maybeBuffer.from(bytes).toString('base64')
  }

  if (typeof btoa === 'function') {
    let binary = ''
    const chunkSize = 0x8000

    for (let index = 0; index < bytes.length; index += chunkSize) {
      binary += String.fromCharCode(...bytes.subarray(index, index + chunkSize))
    }

    return btoa(binary)
  }

  throw new Error('Base64 encoding is not supported in this runtime.')
}
