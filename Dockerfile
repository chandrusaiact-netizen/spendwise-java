# Builds and runs the Spring Boot API (used by Railway). The React site is deployed separately on Netlify.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN ./mvnw -q -B dependency:go-offline
COPY backend/src src
RUN ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/spendwise-backend.jar app.jar
CMD ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
