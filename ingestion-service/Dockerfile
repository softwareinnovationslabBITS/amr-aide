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

COPY --from=build /app/target/*.jar app.jar

RUN addgroup -S appgroup && adduser -S appuser -G appgroup \
    && mkdir -p /shared/uploads /shared/uploads/staging \
    && chown -R appuser:appgroup /app /shared

USER appuser

HEALTHCHECK --interval=10s --timeout=5s --retries=5 \
    CMD curl -f http://localhost:8089/actuator/health || exit 1

CMD ["java", "-Xmx1024m", "-jar", "app.jar"]

