# Testing

## Offline checks

Run service tests with Java 17 and Maven from the repository root:

```bash
mvn -f ingestion-service/pom.xml test
mvn -f clinical-analytical-service/pom.xml test
mvn -f surveillance-analytical-service/pom.xml test
mvn -f talk-to-data-service/pom.xml test
mvn -f iam-service/pom.xml test
mvn -f notification-service/pom.xml test
mvn -f spring-cloud-gateway/pom.xml test
```

Frontend checks require Node.js and installed dependencies:

```bash
cd web-gateway
npm ci
npm run typecheck
CI=true npm test -- --watchAll=false --runInBand
```

Inference checks use the service's Python dependencies:

```bash
python3 -m unittest discover -s inference-service/tests
```

Unit tests cover transformation and join logic, normalization, validation, security rules and UI behavior without a running application stack.

## Manual verification

AI Ingestion was manually verified using targeted scripts that compared source records, previews and stored outputs, including reviewer refinement and failure recovery. Talk-to-Data queries were manually verified by checking generated SQL, returned values and explanations against independent database calculations.
