# Security setup and notifications

## JWT and identity propagation

IAM signs HS512 access tokens with the base64-decoded `JWT_SECRET`. Tokens carry the user ID as subject, email, role, issuer, expiry and a token ID. `JWT_ISSUER` must match the gateway configuration; `JWT_EXPIRATION` is in milliseconds. Generate a separate strong secret for each deployment and use the same configured value across trusted services.

Browser requests send `Authorization: Bearer <token>`. The gateway validates JWTs and checks Redis revocation state. It removes caller-supplied identity headers and sets `X-User-ID`, `X-User-Email`, `X-User-Role`, `X-Identity-Timestamp` and `X-Identity-Signature`.

The HMAC signature binds the HTTP method, target, identity and timestamp. Spring services verify it and reject timestamps outside the 60-second window. Internal HTTP clients sign their own requests with the configured service identity. Token signing and forwarded-identity signing have different algorithms and purposes, although the current implementation uses the shared `JWT_SECRET` configuration for both.

The Flask inference service checks forwarded roles but does not independently verify the Spring identity signature. Its security boundary is the private network and authenticated gateway. Backend service ports must remain private.

## Roles, sessions and analytical access

`ADMIN` manages accounts, datasets, mappings, model activation and maintenance. `VIEWER` accesses permitted analytical, prediction and TTD operations. TTD conversations additionally require the original owner and selected domain.

IAM hashes passwords with BCrypt using `BCRYPT_STRENGTH`, default 12. `ADMIN_EMAIL` and `ADMIN_PASSWORD` seed the administrator when absent. Logout revokes the token in Redis. The UI stores its access token, user and expiry locally and clears them on logout or expiry; TLS is required at the external deployment boundary.

Read-only analytical execution uses `QUERY_DB_USER` and a distinct `QUERY_DB_PASSWORD`. SQL validation, database privileges, active-data policies, row caps and deadlines apply independently of model instructions. Validation does not establish semantic correctness.

Groovy preview and approved execution default to `INGESTION_GROOVY_EXECUTION_MODE=isolated`: a separate JVM in the ingestion container applies syntax/import restrictions and memory/time limits. This is a process boundary, not a separate operating-system sandbox. The explicit `in_process` mode removes that boundary.

## Email flows

IAM calls the notification service for signup/login/reset OTP. Ingestion sends lifecycle events. Administrators can send broadcasts. The notification service sends SMTP mail and uses IAM to resolve broadcast recipients.

| Setting | Meaning |
| --- | --- |
| `AUTH_OTP_ENABLED` | Enables IAM OTP flows; default `true` |
| `INGESTION_EMAIL_NOTIFICATIONS_ENABLED` | Enables job lifecycle email; default `true` |
| `SMTP_HOST`, `SMTP_PORT` | SMTP server; shipped defaults are Gmail and port 587 |
| `SMTP_USERNAME`, `SMTP_PASSWORD` | Deployment SMTP credentials |
| `SMTP_FROM_EMAIL`, `SMTP_FROM_NAME` | Sender identity; default name `AMR AIDE Notifications` |
| `SMTP_TIMEOUT_MS` | Connect, read and write deadlines; default 5000 ms |

For local work without SMTP, disable both feature flags in `.env`. These are independent controls; disabling job mail does not disable OTP. Broadcast remains an administrator operation and requires working SMTP. Mail delivery is not part of a database ingestion transaction.

Keep credentials in `.env`, protect shared storage/backups, and load only trusted model artifacts. [Deployment](deployment.md) describes public ports and configuration precedence. [IAM](../iam-service/README.md), [gateway](../spring-cloud-gateway/README.md) and [notifications](../notification-service/README.md) list their API contracts.
