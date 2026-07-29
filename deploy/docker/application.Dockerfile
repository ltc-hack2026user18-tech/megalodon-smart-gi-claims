# syntax=docker/dockerfile:1.7

FROM maven:3.9.11-eclipse-temurin-21 AS build

ARG MODULE
ARG ARTIFACT
ARG PROJECT_VERSION=0.1.0-SNAPSHOT

WORKDIR /workspace
COPY . .

RUN --mount=type=cache,target=/root/.m2 \
    sh ./mvnw -B -ntp -pl "${MODULE}" -am clean package -DskipTests \
    && cp "${MODULE}/target/${ARTIFACT}-${PROJECT_VERSION}.jar" /workspace/application.jar

FROM eclipse-temurin:21-jre-noble AS runtime

RUN groupadd --system --gid 10001 smartgi \
    && useradd --system --uid 10001 --gid smartgi --home-dir /app smartgi \
    && apt-get update \
    && apt-get install --yes --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY --from=build --chown=10001:10001 /workspace/application.jar /app/application.jar

USER 10001:10001

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/application.jar"]