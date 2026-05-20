FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY out/ ./classes/
ENTRYPOINT ["java", "-cp", "classes", "cortex.SimulationRunner"]
