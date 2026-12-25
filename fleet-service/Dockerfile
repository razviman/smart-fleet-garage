# --- build stage: compile the Spring Boot jar with the Maven wrapper ---
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
# mvnw may have Windows line endings (CRLF) after a checkout on Windows, which Linux cannot run
RUN sed -i "s/\r$//" mvnw && chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src src
RUN ./mvnw -q -B package -DskipTests

# --- run stage: only the JRE and the jar, much smaller image ---
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
# small heap so the whole stack fits on an 8 GB laptop; override with JAVA_TOOL_OPTIONS
ENV JAVA_TOOL_OPTIONS="-Xmx384m -XX:+UseSerialGC"
ENTRYPOINT ["java", "-jar", "app.jar"]
