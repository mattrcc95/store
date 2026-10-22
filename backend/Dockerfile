# Production image of the backend. Build context = backend/ (see .dockerignore):
#   docker build -t store-backend backend
# Configuration comes only from environment variables at run time (see the root README, "Deployment"); nothing secret is
# baked into the image.

FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
# Dependencies first, so they stay cached while only the sources change.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests && cp target/store-*.jar app.jar

FROM eclipse-temurin:17-jre
# Unprivileged user: the app never needs root.
RUN useradd --system --no-create-home --shell /usr/sbin/nologin store
USER store
WORKDIR /app
COPY --from=build /src/app.jar app.jar
# Sized for small instances (512 MB): heap capped at 60% of the container memory, single-threaded GC.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -Xss512k"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
