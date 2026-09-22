# Imagem de producao da API (Render).
#
# Build em duas etapas: o Maven compila com JDK 21 e a imagem final leva so o
# JRE e o jar — sem codigo-fonte, sem Maven, sem cache de dependencias.
#
# Usa o Maven da imagem oficial em vez do ./mvnw: o wrapper esta versionado
# sem bit de execucao (checkout Windows) e falharia num container Linux.
# Mesma linha 3.9 fixada em .mvn/wrapper/maven-wrapper.properties.
#
# Testes nao rodam aqui: sao de integracao e precisam de um Postgres real.
# Rode `./mvnw test` antes de publicar (ver README).

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Dependencias primeiro: mudar codigo nao invalida esta camada.
COPY pom.xml .
RUN mvn -q -B dependency:go-offline

COPY src ./src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 10001 --no-create-home terapia
COPY --from=build /build/target/*.jar app.jar
USER terapia

# Perfil de producao por padrao: sem as variaveis obrigatorias (JWT_SECRET,
# DB_*, CORS_ALLOWED_ORIGINS) a aplicacao recusa subir, em vez de subir com
# credencial de desenvolvimento.
ENV SPRING_PROFILES_ACTIVE=prod
# Respeita o limite de memoria do container em vez da memoria da maquina.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"

# Sem EXPOSE fixo: a porta vem de PORT (injetada pelo Render) ou SERVER_PORT.
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
