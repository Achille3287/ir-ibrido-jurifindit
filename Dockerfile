FROM gradle:9.9.4-jdk21 AS build
WORKDIR /project
COPY settings.gradle build.gradle ./
COPY src ./src
RUN gradle --no-daemon installDist

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /project/build/install/ir-ibrido-jurifindit /app
ENTRYPOINT ["/app/bin/ir-ibrido-jurifindit"]
