# ---------- Etapa 1: compilar con Maven y JDK 21 ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
# Las pruebas corren en GitHub Actions (CI); aqui solo se empaqueta el jar.
RUN mvn -B -DskipTests clean package

# ---------- Etapa 2: imagen liviana solo con el JRE ----------
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8081
# MaxRAMPercentage: deja memoria libre para el sistema en el plan gratuito de Render (512 MB).
# Render inyecta la variable PORT y application.yml la lee (server.port: ${PORT:8081}).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
