# Il frontend resta nel suo repository. Il commit fisso rende ripetibile la build.
FROM node:24-alpine AS frontend
ARG FRONTEND_REF=f1f05c30664d87ed17cd2a1159b52bde857fc710
WORKDIR /frontend
ADD https://codeload.github.com/Joselinedesouza/Du-Spicci-FE/tar.gz/${FRONTEND_REF} /tmp/frontend.tar.gz
RUN tar -xzf /tmp/frontend.tar.gz --strip-components=1 -C /frontend \
    && npm ci \
    && npm test \
    && npm run build

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
COPY --from=frontend /frontend/dist ./src/main/resources/static
RUN mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /build/target/du-spicci-0.0.1-SNAPSHOT.jar /app/app.jar
ENV JAVA_TOOL_OPTIONS="-Xms64m -Xmx256m -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=48m -Xss512k -XX:+UseSerialGC"
USER 10001:10001
EXPOSE 10000
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
