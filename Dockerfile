# Build and test with Maven, then copy the jar into a small Java runtime image.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
COPY test test
RUN mvn -B verify

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/stock-portfolio-manager.jar app.jar
# Saved portfolios and cached prices live here; mount a volume to keep them.
VOLUME ["/app/portfolios", "/app/trading"]
# A container has no display, so run the text interface.
# Pass your key with: docker run -it -e ALPHAVANTAGE_API_KEY=... stock-portfolio-manager
ENTRYPOINT ["java", "-jar", "app.jar", "-text"]
