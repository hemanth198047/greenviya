FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:21-jre
RUN useradd --system app && mkdir -p /app/data && chown app /app/data
WORKDIR /app
COPY --from=build /src/target/greenviya.jar .
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "greenviya.jar"]
