# Build stage
FROM maven:3.9.11-eclipse-temurin-17 AS build

WORKDIR /app

ARG MAVEN_OPTS="-Xmx768m -XX:ActiveProcessorCount=2"

COPY pom.xml .

RUN mvn dependency:go-offline -B

COPY src ./src

RUN mvn clean package

# Production stage
FROM eclipse-temurin:17-jre-alpine

RUN apk add --no-cache curl

WORKDIR /app

ENV JAVA_TOOL_OPTIONS="-XX:InitialRAMPercentage=20 -XX:MaxRAMPercentage=65 -XX:+ExitOnOutOfMemoryError"

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build --chown=appuser:appgroup /app/target/*.jar app.jar

RUN mkdir -p /shared/uploads && chown -R appuser:appgroup /app /shared

USER appuser

HEALTHCHECK --interval=10s --timeout=5s --retries=5 \
    CMD curl -f http://localhost:8086/actuator/health || exit 1

CMD ["java", "-jar", "app.jar"]
