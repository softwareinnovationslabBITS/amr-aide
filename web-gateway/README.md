# Web Gateway

React/TypeScript application built with MUI, Recharts and Redux/Saga. Nginx serves static assets and proxies `/auth/*`, `/api/*` and authenticated progress streams to the API gateway.

## Screens and data flow

Clinical and Surveillance provide filters, charts and raw-data browsing. Ingestion Studio handles source staging, AI preparation or explicit templates, preview/code inspection, refinement, approval and job submission. Data Management controls progress and analytical availability. TTD retains conversation context; prediction screens fetch their input schema from the inference service.

Administrator screens manage users, templates, taxonomies, model activation, cache/vector maintenance and broadcasts. Genomic remains disabled. [UI guide](../docs/ui-guide.md) documents the screen workflow and [analytical workspaces](../docs/analytical-workspaces.md) defines counting rules.

API paths are in `src/config/api.ts`; page routes are in `src/config/routes.ts`. Shared request helpers attach bearer tokens and clear expired sessions. Session token, user and expiry use browser local storage. SSE uses authenticated fetch and supports reconnect/abort; tokens are not passed in progress-stream URLs.

Source preparation sends the domain, staged path and selected template/AI-only mode. Submission sends the validated mapping and server-issued approval ID. The UI displays backend review suggestions but does not infer narrow optional-field warnings itself. A failed refinement remains separate from an earlier valid candidate.

## Configuration

| Setting or file | Value/purpose |
| --- | --- |
| `WEB_GATEWAY_PORT` | Host port, default 3000; Nginx still listens on container port 3000 |
| `nginx.conf` upstream | Internal `spring-cloud-gateway:8080`; update alongside an internal gateway port/name change |
| `nginx.conf` upload limit | 2 GiB; backend multipart and codec limits also apply |
| `nginx.conf` SSE locations | Unbuffered progress streams; one-hour proxy read/write deadlines |
| `src/config/api.ts` | Relative same-origin auth/API endpoints; no workstation-specific base path |
| `src/utils/storage.ts` | Session storage keys and expiry handling |

Container `env_file` values do not rewrite compiled React code or Nginx literals. Deployment changes to those files require a rebuild. External TLS and host access controls belong at the deployment boundary.

## Development checks

```bash
npm ci
npm run typecheck
CI=true npm test -- --watchAll=false --runInBand
npm run build
```

`npm start` runs the UI development server without a supplied backend proxy. Compose provides the complete Nginx/API path. [Deployment](../docs/deployment.md) lists startup and model setup; [testing](../docs/testing.md) separates DOM checks from browser layout and live backend checks.
