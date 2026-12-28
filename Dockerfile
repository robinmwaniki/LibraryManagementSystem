# Build the application with Maven and Java 21.
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
# Resolve dependencies during the package build; dependency:go-offline also
# resolves optional transitive WebJar metadata that is not required at runtime.
RUN mvn -B -DskipTests clean package

# Run the packaged Spring Boot application on a slim JRE.
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 --create-home appuser
COPY --from=build /workspace/target/LibraryManagementSystem-0.0.1-SNAPSHOT.jar app.jar
USER appuser
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
