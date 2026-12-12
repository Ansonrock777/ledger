# M9.2: the API as a container image. Multi-stage: the JDK and Maven exist only in the build stage;
# the final image has a JRE, one jar and a non-root user.

# ---- build stage ----
# The official Maven image, same Maven version as the project's wrapper (3.9.16) and JDK 25. The
# plain temurin image has no curl or unzip, which the wrapper's download needs.
FROM maven:3.9.16-eclipse-temurin-25 AS build
WORKDIR /src
# Dependencies first, so they are cached until pom.xml changes.
COPY pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY src/ src/
# Tests need Docker (Testcontainers), which is not available inside an image build; CI runs them
# (`mvnw verify`) on every pull request before anything is merged.
RUN mvn -q -B package -DskipTests && cp target/ledger-api-*.jar /src/app.jar

# ---- run stage ----
FROM eclipse-temurin:25-jre
# A system user with no shell and no home: the app cannot change files it does not own.
RUN useradd --system --no-create-home --shell /usr/sbin/nologin ledger
WORKDIR /app
COPY --from=build --chown=ledger:ledger /src/app.jar app.jar
USER ledger
EXPOSE 8080
ENV TZ=UTC
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Duser.timezone=UTC", "-jar", "/app/app.jar"]
