# Build stage
FROM maven:3.9.11-eclipse-temurin-17 AS build

WORKDIR /app

COPY pom.xml .

RUN mvn dependency:go-offline -B

COPY src ./src

RUN mvn clean package

# Production stage
FROM eclipse-temurin:17-jre-alpine

RUN apk add --no-cache curl

WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build --chown=appuser:appgroup /app/target/*.jar app.jar

USER appuser

HEALTHCHECK --interval=30s --timeout=10s --retries=10 --start-period=60s \
    CMD curl -f http://localhost:8088/actuator/health || exit 1

CMD ["java", "-jar", "app.jar"]

