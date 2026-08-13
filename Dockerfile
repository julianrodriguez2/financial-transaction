# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk-alpine AS build

WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw
COPY src/ src/
RUN ./mvnw --batch-mode --no-transfer-progress -DskipTests package

FROM eclipse-temurin:21-jre-alpine

RUN addgroup -S reconforge \
    && adduser -S -G reconforge -h /app reconforge \
    && apk add --no-cache su-exec \
    && mkdir -p /var/lib/reconforge/storage \
    && chown -R reconforge:reconforge /var/lib/reconforge
WORKDIR /app
COPY --from=build --chown=reconforge:reconforge /workspace/target/*.jar /app/app.jar
COPY docker-entrypoint.sh /app/docker-entrypoint.sh
RUN chmod 0555 /app/docker-entrypoint.sh

EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=production

HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=12 \
  CMD wget -q -O /dev/null http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["/app/docker-entrypoint.sh"]
CMD ["java", "-jar", "/app/app.jar"]
