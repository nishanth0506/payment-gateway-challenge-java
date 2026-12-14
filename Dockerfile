FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace
COPY . .
# tests need docker (testcontainers) so they run outside the image build
RUN ./gradlew --no-daemon bootJar -x test

FROM eclipse-temurin:17-jre
RUN groupadd --system app && useradd --system --gid app app
USER app
COPY --from=build /workspace/build/libs/*-SNAPSHOT.jar /app/app.jar
ENV LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs
EXPOSE 8090
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
