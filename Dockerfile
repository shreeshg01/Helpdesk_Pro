# ---- build stage ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# ---- run stage ----
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 helpdesk
COPY --from=build /app/target/helpdesk-pro-*.jar app.jar
USER helpdesk
EXPOSE 8080
# Health checks are done by the platform (ECS / load balancer) against /actuator/health/liveness
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
