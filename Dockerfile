# Stage 1: Compile Java backend
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY Main.java ./
COPY lib ./lib
RUN javac -cp ".:lib/sqlite-jdbc-3.55.0.0.jar" Main.java

# Stage 2: Runtime image
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/*.class ./
COPY lib ./lib
COPY public ./public

# Render injects the PORT environment variable at runtime
ENV PORT=8081
EXPOSE 8081

# Pass PORT (default 8081) as args[0] to Main
CMD ["sh", "-c", "exec java -cp '.:lib/sqlite-jdbc-3.55.0.0.jar' Main \"${PORT:-8081}\""]
