FROM eclipse-temurin:17-jdk
WORKDIR /app
COPY Main.java ./Main.java
COPY public ./public
RUN javac Main.java
ENV PORT=8081
EXPOSE 8081
CMD ["java", "Main"]
