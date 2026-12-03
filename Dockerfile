FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /app
COPY gradlew build.gradle.kts settings.gradle.kts ./
COPY gradle ./gradle
COPY src ./src
RUN ./gradlew --no-daemon bootJar && find build/libs -name '*.jar' ! -name '*-plain.jar' -exec cp {} /app/cairn.jar \;

FROM eclipse-temurin:21-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* && useradd --system --uid 10001 cairn
WORKDIR /app
COPY --from=build --chown=cairn:cairn /app/cairn.jar ./cairn.jar
USER cairn
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "cairn.jar"]
