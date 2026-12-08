FROM gradle:8.11-jdk21 AS build
WORKDIR /home/gradle/src
COPY --chown=gradle:gradle . .
RUN gradle installDist --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /home/gradle/src/build/install/norineats-backend /app
EXPOSE 8080
CMD ["/app/bin/norineats-backend"]

