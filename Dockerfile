FROM eclipse-temurin:25-jdk@sha256:52caa0722fa695e3a66e032aaae9d3aac46662fdb8b63dfa81456050226eed75 AS builder

WORKDIR /workspace

COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
RUN ./gradlew --version

COPY src ./src
RUN ./gradlew bootJar --no-daemon

FROM gcr.io/distroless/java25-debian13:latest@sha256:954d156a5bc4f3a7ccd53b2e07cb7b246f50a0ccd77713a7fb735e8d86432815

WORKDIR /app
COPY --from=builder /workspace/build/libs/*.jar /app/app.jar

USER nonroot:nonroot
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
