FROM eclipse-temurin:25-jre-noble
WORKDIR /app
ARG JAR_FILE=target/*.jar
COPY ${JAR_FILE} app.jar
EXPOSE 4008
ENTRYPOINT ["java", "-jar", "app.jar"]
