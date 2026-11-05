# Imagen del backend para desplegar (Railway, Render, etc.) o correr con docker compose --profile app.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
# mvnw puede venir con saltos de línea de Windows (CRLF)
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -q dependency:go-offline
COPY src/ src/
RUN ./mvnw -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 phishguard && mkdir -p /data/comprobantes && chown phishguard /data/comprobantes
COPY --from=build /app/target/phishguard-peru-*.jar app.jar
USER phishguard
ENV PHISHGUARD_STORAGE_DIR=/data/comprobantes
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
