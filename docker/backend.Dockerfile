# Build Maven con el wrapper y Java 21 (sin depender del JDK de Windows).
FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /build
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw
COPY src/ src/
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 ticketflow \
    && useradd --system --uid 10001 --gid 10001 --no-create-home ticketflow \
    && mkdir -p /app/uploads/eventos \
    && chown -R ticketflow:ticketflow /app
COPY --from=build /build/target/ticketflow-0.0.1-SNAPSHOT.jar /app/app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
