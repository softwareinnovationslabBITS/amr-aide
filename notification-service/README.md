# Notification service

Sends SMTP email for account verification, password reset, ingestion lifecycle events and administrator broadcasts. It does not own analytical records or participate in their commit transaction.

## API contracts

| Operation | Request fields | Response |
| --- | --- | --- |
| `POST /api/notifications/email/otp` | `email`, `otp`, `purpose`, optional `firstName` | Notification status and recipient count |
| `POST /api/notifications/events/ingestion` | `toEmail`, `jobId`, `fileName`, `domain`, `eventType`; optional `totalRows`, `persistedRows`, `failedRows`, `durationSeconds`, `extraDetails` | Notification status and recipient count |
| `POST /api/notifications/broadcast` | Nonempty `subject`, `message`, optional `includeAdmins` | Delivery summary; administrator role required |

IAM and ingestion make signed internal requests. Broadcast resolves recipients through IAM using a signed identity. The response does not prove that an email reached the recipient's inbox. SMTP errors remain separate from successful database commits.

## Configuration

| Setting | Supplied value or requirement | Purpose |
| --- | --- | --- |
| `NOTIFICATION_SERVICE_PORT` | 8090 | Internal HTTP port |
| `SMTP_HOST`, `SMTP_PORT` | `smtp.gmail.com`, 587 | Mail server |
| `SMTP_USERNAME`, `SMTP_PASSWORD` | Required for actual delivery | SMTP authentication |
| `SMTP_FROM_EMAIL`, `SMTP_FROM_NAME` | Configured sender; `AMR AIDE Notifications` name | Sender identity |
| `SMTP_TIMEOUT_MS` | 5000 ms | SMTP connect/read/write deadlines |
| `JWT_SECRET` | Required | Trusted identity verification/signing |
| `IAM_SERVICE_URL` | Internal IAM URL | Broadcast recipient lookup |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | `redis`, 6379; password required | Service Redis connection |
| `LOG_LEVEL` | `INFO` | Application logs |

SMTP authentication and STARTTLS are enabled in application configuration. `AUTH_OTP_ENABLED` is consumed by IAM, and `INGESTION_EMAIL_NOTIFICATIONS_ENABLED` by ingestion; they control callers, not a global notification-service shutdown. Disable both for local use without email. Broadcast still requires configured SMTP.

`/actuator/health` and `/actuator/prometheus` support operations. Mail-server health probing is disabled, so a healthy service does not verify SMTP delivery. See [security and notification flows](../docs/security-and-notifications.md) and [deployment](../docs/deployment.md).
