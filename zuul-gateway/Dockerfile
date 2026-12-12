<<<<<<< HEAD
# Java 11 : Spring Boot 2.3 / Zuul 1 ne fonctionne pas sur Java 21
# Etape 1 : Build
FROM maven:3.9-eclipse-temurin-11 AS builder
WORKDIR /build
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B clean package -DskipTests

# Etape 2 : Runtime (JRE seulement + le JAR)
FROM eclipse-temurin:11-jre-alpine
WORKDIR /app
COPY --from=builder /build/target/*.jar app.jar
EXPOSE 8765
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
=======
# Java 11 : Spring Boot 2.3 / Zuul 1 ne demarre pas correctement sur Java 21
FROM eclipse-temurin:11-jre
WORKDIR /app
COPY target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
>>>>>>> aa1b7c644781544faeea46b9e17565e9b8aea633
