# syntax=docker/dockerfile:1.7

FROM node:24.13.0-alpine AS web-build

ARG VITE_DEV_PERSONAS=false
ARG VITE_AUTH_MODE=demo

WORKDIR /workspace/apps/web
COPY apps/web/package.json apps/web/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci

COPY apps/web/ ./
ENV VITE_DEV_PERSONAS=${VITE_DEV_PERSONAS}
ENV VITE_AUTH_MODE=${VITE_AUTH_MODE}
RUN npm run build

FROM maven:3.9.11-eclipse-temurin-21 AS api-build

WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2 \
    sh ./mvnw -B -ntp -pl apps/api -am clean package -DskipTests \
    && cp apps/api/target/smart-gi-claims-api-0.1.0-SNAPSHOT.jar /workspace/application.jar

FROM eclipse-temurin:21-jre-noble AS runtime

RUN groupadd --system --gid 10001 smartgi \
    && useradd --system --uid 10001 --gid smartgi --home-dir /app smartgi \
    && apt-get update \
    && apt-get install --yes --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY --from=api-build --chown=10001:10001 /workspace/application.jar /app/application.jar
COPY --from=web-build --chown=10001:10001 /workspace/apps/web/dist/ /app/static/

USER 10001:10001

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/application.jar"]