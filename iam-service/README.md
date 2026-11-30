# IAM service

Owns accounts, BCrypt password hashes, administrator bootstrap, OTP flows, JWT issuance and token revocation. Uses IAM PostgreSQL for accounts and Redis for transient authentication state; email is delegated to the notification service.

## APIs and fields

| Operation | Input/output |
| --- | --- |
| `POST /auth/signup` | `email`, `password`, `firstName`, `lastName`; account creation or pending signup OTP |
| `POST /auth/signup/verify-otp` | `email`, `otp`; completes pending signup |
| `POST /auth/login` | `email`, `password`; access token/profile or `requireOtp=true` |
| `POST /auth/verify-otp` | `email`, `otp`; completes login |
| `POST /auth/forgot-password`, `/reset-password` | `email` for initiation; `email`, `otp`, `newPassword` for reset |
| `POST /auth/extend-token` | Current bearer token; renewed token/profile when allowed |
| `POST /auth/logout` | Current bearer token; revocation in Redis |
| `GET /auth/whoami`, `/validate`, `/admin-check` | Authenticated identity, session state or administrator check |
| `/auth/users/*` | Administrator listing, promotion, activation, inactivation and deletion |

Successful authentication returns `accessToken`, `expiresIn` in seconds, `userId`, `email`, `role`, names and OTP status where applicable. Tokens contain subject, email, role, issuer, token ID and expiry. Tokens are HS512-signed using the decoded base64 secret. OTP/pending-registration state expires in Redis; signup OTP lasts 10 minutes. The service checks bounded OTP attempts.

`ADMIN_EMAIL` and `ADMIN_PASSWORD` seed an absent administrator; changing those settings does not overwrite an existing account. `AUTH_OTP_ENABLED` controls authentication OTP independently of ingestion mail. Redis is required for revocation and transient login/OTP state.

## Configuration

| Setting | Supplied value or requirement | Purpose |
| --- | --- | --- |
| `IAM_SERVICE_PORT` | 8088 | Internal HTTP port |
| `DB_URL` | Derived from `IAM_DB_HOST`, `IAM_DB_NAME`, `POSTGRES_PORT` | IAM PostgreSQL |
| `DB_USER`, `DB_PASSWORD` | Required | Database credentials |
| `JWT_SECRET` | Required base64 secret | HS512 signing; shared trusted-identity verification/signing |
| `JWT_ISSUER` | `amr-surveillance-iam` | Token issuer |
| `JWT_EXPIRATION` | 1800000 ms | Access-token lifetime |
| `BCRYPT_STRENGTH` | 12 | Password hashing cost |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Configured seed email; password required | Initial administrator |
| `AUTH_OTP_ENABLED` | `true` | Signup/login OTP behavior |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | `redis`, 6379; password required | Authentication state |
| `NOTIFICATION_SERVICE_URL` | Internal notification URL | OTP delivery |
| `HIBERNATE_JDBC_BATCH_SIZE` | Shared Compose value 50; service fallback 20 | JDBC batching |
| `SPRING_JPA_SHOW_SQL`, `LOG_LEVEL` | `false`, `INFO` | SQL/application logging |

Schema initialization uses `src/main/resources/schema.sql`; old schemas are not migrated. Health/metrics use `/actuator/health` and `/actuator/prometheus`. See [security and email setup](../docs/security-and-notifications.md), [deployment](../docs/deployment.md) and [authentication tests](../docs/testing.md).
