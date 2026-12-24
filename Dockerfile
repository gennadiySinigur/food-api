# Build stage
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests
# The AOT cache works only with the unpacked application.
RUN java -Djarmode=tools -jar target/food-api-*.jar extract --destination application --application-filename app.jar

# Run stage
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /app/application ./
# Keep the heap inside the 512 MB of a free Render instance.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k"
# Training run: starts the app once and saves its loaded classes in app.aot, which halves the start time.
# It runs here so that the JVM, the jars and the JVM options are the ones used later.
# -Xmx keeps the heap layout independent of the build machine's memory.
# No database is involved: the URL leads nowhere, Flyway is off and Hibernate is told not to connect or touch a schema.
RUN DB_URL=jdbc:postgresql://127.0.0.1:1/none \
    java -Xmx358m -XX:AOTCacheOutput=app.aot -Dspring.context.exit=onRefresh -jar app.jar \
      --spring.flyway.enabled=false \
      --spring.jpa.hibernate.ddl-auto=none \
      --spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
      --spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
    && test -s app.aot
EXPOSE 8080
# If the cache does not fit the JVM, Java logs a warning and starts without it.
ENTRYPOINT ["java", "-XX:AOTCache=app.aot", "-jar", "app.jar"]
