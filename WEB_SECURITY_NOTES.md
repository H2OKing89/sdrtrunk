# Web Security Notes

## JWT Query-Token Fallback

The preferred authentication mechanism is the `Authorization: Bearer <token>` header.

A limited query-parameter fallback (`?token=...`) exists only for browser media paths where setting request headers is not practical (for example native `<audio src="...">` transport behavior).

### Risks

- Query parameters can be exposed in browser history.
- Query parameters may be logged by proxies and infrastructure.
- Query parameters can leak via the `Referer` header.

### Mitigations

- Restrict query-token acceptance to audio streaming endpoints only.
- Accept only short-lived access tokens (no refresh tokens).
- Do not log raw token values.
- Keep normal API authentication header-based.
- Enforce HTTPS: require TLS for all token-bearing endpoints; reject/redirect plain HTTP.
- Query-string tokens sent over HTTP are trivially intercepted in transit, so TLS is mandatory for this fallback.

### Recommended Alternatives

- Use header-based bearer auth whenever possible.
- Prefer `fetch` or XHR transports where headers are controllable.
- Keep token lifetimes short and rotate regularly.
