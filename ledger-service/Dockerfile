# ============================================================================
# ledger-service — multi-stage cloud build. Build context is the REPOSITORY ROOT.
# On Render set:
#     dockerfilePath: ledger-service/Dockerfile
#     dockerContext:  .
# ============================================================================

# ---- Stage 1: build ---------------------------------------------------------
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# All module POMs so Maven can read the full project (we build ledger-service + common).
COPY pom.xml ./
COPY common/pom.xml common/pom.xml
COPY wallet-service/pom.xml wallet-service/pom.xml
COPY ledger-service/pom.xml ledger-service/pom.xml
COPY api-gateway/pom.xml api-gateway/pom.xml

RUN mvn -q -B -pl ledger-service -am dependency:go-offline || true

COPY common/src common/src
COPY ledger-service/src ledger-service/src

RUN mvn -q -B -pl ledger-service -am -DskipTests clean package

# ---- Stage 2: run -----------------------------------------------------------
FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app

RUN groupadd --system app && useradd --system --gid app app
USER app

COPY --from=build /workspace/ledger-service/target/ledger-service-*.jar /app/app.jar

EXPOSE 8082

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
