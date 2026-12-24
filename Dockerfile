FROM eclipse-temurin:25-jdk AS build
WORKDIR /build
RUN apt-get update && apt-get install -y --no-install-recommends git unzip && rm -rf /var/lib/apt/lists/*

COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY scripts/instalar-cfdi-core.sh scripts/
# En su propia capa: solo se repite si cambia el script o el pom, no con cada cambio de código.
RUN scripts/instalar-cfdi-core.sh

COPY src src
# Las pruebas corren en el CI; aquí harían falta contenedores dentro del contenedor.
RUN ./mvnw -B -ntp -q -DskipTests package \
  && java -Djarmode=tools -jar target/cfdi-api-*.jar extract --destination app \
  && mv app/cfdi-api-*.jar app/cfdi-api.jar

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --no-create-home app
COPY --from=build /build/app ./
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "cfdi-api.jar"]
