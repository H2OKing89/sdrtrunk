import { sanitizeRedirectPath } from './routing'

export function resolveLoginRedirectTarget(pathname: string, search = '', hash = ''): string {
  const attemptedPath = `${pathname}${search}${hash}`
  return sanitizeRedirectPath(attemptedPath === '/login' ? null : attemptedPath)
}

export function resolveAuthenticatedRedirectTarget(search: string): string {
  const params = new URLSearchParams(search)
  return sanitizeRedirectPath(params.get('redirect'))
}