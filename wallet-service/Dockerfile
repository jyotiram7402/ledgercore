# ============================================================================
# wallet-service — multi-stage cloud build.
#
# Build context is the REPOSITORY ROOT (so the parent POM and the `common`
# module are available). On Render set:
#     dockerfilePath: wallet-service/Dockerfile
#     dockerContext:  .
#
# Stage 1 builds a fat jar using a pinned Maven + JDK 21 image (no local build
# tools required — everything happens in the cloud). Stage 2 runs it on a slim
# JRE. Java version and base images are pinned by digest-free explicit tags.
# ============================================================================

# ---- Stage 1: build ---------------------------------------------------------
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# Copy ALL module POMs first (Maven must be able to read every module the parent
# declares, even though we only build wallet-service + common below). This also
# leverages Docker layer caching for dependencies.
COPY pom.xml ./
COPY common/pom.xml common/pom.xml
COPY wallet-service/pom.xml wallet-service/pom.xml
COPY ledger-service/pom.xml ledger-service/pom.xml
COPY api-gateway/pom.xml api-gateway/pom.xml

# Warm the dependency cache (best-effort; ignore failure on first cold build).
RUN mvn -q -B -pl wallet-service -am dependency:go-offline || true

# Copy the sources.
COPY common/src common/src
COPY wallet-service/src wallet-service/src

# Build only wallet-service and its required modules (common). Tests are run in
# CI / by reviewers; the deploy build skips them for speed and because the
# author cannot run a local build to pre-verify.
RUN mvn -q -B -pl wallet-service -am -DskipTests clean package

# ---- Stage 2: run -----------------------------------------------------------
FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app

# Run as a non-root user.
RUN groupadd --system app && useradd --system --gid app app
USER app

COPY --from=build /workspace/wallet-service/target/wallet-service-*.jar /app/app.jar

# Render provides $PORT; the app binds to it via server.port=${PORT:8081}.
EXPOSE 8081

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
