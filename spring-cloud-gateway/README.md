# API gateway

Routes browser/API requests to backend services. Applies bearer-token validation, Redis-backed revocation and request limits, then forwards a signed user identity.

## Routing and authentication

Public authentication routes permit login/signup/OTP flows. Protected routes cover user administration, Clinical/Surveillance analytics, ingestion, TTD, inference and notifications. Route definitions and backend targets are in `GatewayApplication`; changing a shared service URL elsewhere does not automatically change these targets.

The authentication filter removes supplied `X-User-*` and `X-Identity-*` headers. It sets authenticated user ID/email/role, a millisecond timestamp and an HMAC-SHA256 signature covering the method, request target and identity. Spring services verify this signature before applying permissions. `X-Trace-ID` correlates requests and logs.

Web Gateway proxies traffic to internal port 8080. The API gateway has no default published host port. Its permissive WebFlux security chain delegates token enforcement to the route authentication filter; protected routes must retain that filter. Public and protected rate limits are separate.

## Configuration

| Setting | Supplied value or requirement | Purpose |
| --- | --- | --- |
| `GATEWAY_PORT` | 8080 | Internal listener; keep Nginx target aligned |
| `JWT_SECRET` | Required | JWT validation and forwarded-identity signing |
| `JWT_ISSUER` | `amr-surveillance-iam` | Accepted issuer |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | `redis`, 6379; password required | Revocation and rate-limit state |
| `GATEWAY_PUBLIC_REPLENISH_RATE`, `GATEWAY_PUBLIC_BURST_CAPACITY` | 20 requests/s, burst 40 | Public route bucket |
| `GATEWAY_PROTECTED_REPLENISH_RATE`, `GATEWAY_PROTECTED_BURST_CAPACITY` | 120 requests/s, burst 240 | Protected route bucket |
| `GATEWAY_MAX_IN_MEMORY_SIZE` | 100 MB | Reactive codec buffer bound |
| `GATEWAY_RESPONSE_TIMEOUT` | 600 seconds from `system.env`; service fallback 3600 seconds | Backend response deadline |
| `GATEWAY_CONNECT_TIMEOUT_MS` | 10000 ms | Backend connection deadline |
| `LOG_LEVEL` | `INFO` | Gateway/application logs |

Health/metrics use `/actuator/health` and `/actuator/prometheus`. [Security setup](../docs/security-and-notifications.md) describes trust boundaries; [deployment](../docs/deployment.md) explains environment precedence and external access. Unit tests cover identity signatures, filtering and query-related routing behavior; live authentication checks require the running stack.
