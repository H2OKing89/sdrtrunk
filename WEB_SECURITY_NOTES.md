# Web Security Notes

## Auth Endpoint Rate Limiting

Public auth issuance and session-management routes are now protected by `MutationRateLimiter` (verified in `AuthController` source and `MutationRateLimitedControllerTest`).

Covered paths (verified in `MutationRateLimiter` source):

- `POST /api/v1/auth/token`
- `POST /api/v1/auth/refresh`
- `POST /api/v1/auth/query-token`
- `POST /api/v1/auth/logout`

### Why It Matters

- Reduces brute-force and token-churn pressure on the public auth surface.
- Keeps the expensive auth paths aligned with the broader web-console mutation throttling posture.

### Residual Constraints

- The limiter is per IP and per process, not a distributed control and is **NOT effective against distributed (multi-origin) attacks**.
- Reverse-proxy deployments must preserve the correct client IP in `X-Forwarded-For` for accurate rate-limit attribution; a misconfigured proxy that obscures the real client IP renders the per-IP limiter ineffective.
- `/ws/**` remains unauthenticated by design for trusted-LAN deployments and is not covered by this throttling. Operators running in exposed or multi-tenant environments **must** apply one or more of the following mitigations for `/ws/**`:
  - Enforce firewall rules that restrict the WebSocket port to trusted subnets or IP ranges only.
  - Use network segmentation or a VPN so `/ws/**` is only reachable by authorised clients.
  - Bind the WebSocket listener to an internal or loopback interface (`web.server.bind.address = 127.0.0.1` is the secure default; change only with intent).
  - In reverse-proxy deployments, configure the proxy to forward `X-Forwarded-For` correctly **and** validate the header server-side before trusting it; an attacker who can forge `X-Forwarded-For` can spoof origin IP addresses.

## JWT Query-Token Fallback

The preferred authentication mechanism is the `Authorization: Bearer <token>` header.

A limited query-parameter fallback (`POST /api/v1/auth/query-token` followed by `?token=...`) exists only for browser media paths where setting request headers is not practical (for example native `<audio src="...">` transport behavior). The issuance endpoint is rate-limited, but the fallback should still be treated as an exception path rather than the default authentication mechanism.

### Risks

- Query parameters can be exposed in browser history.
- Query parameters may be logged by proxies and infrastructure.
- Query parameters can leak via the `Referer` header.

### Mitigations

- Restrict query-token acceptance to audio streaming endpoints only.
- Accept only short-lived access tokens (no refresh tokens).
- Do not log raw token values.
- Keep normal API authentication header-based.
- Enforce HTTPS: require TLS for all token-bearing endpoints; reject or redirect plain HTTP. Query-string token usage (the `?token=...` fallback) is only acceptable over TLS — query-string tokens sent over plain HTTP are trivially intercepted in transit.

### Recommended Alternatives

- Use header-based bearer auth whenever possible.
- Prefer `fetch` or XHR transports where headers are controllable.
- Keep token lifetimes short and rotate regularly.
