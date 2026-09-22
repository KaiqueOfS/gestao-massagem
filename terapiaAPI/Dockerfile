# Imagem de producao da API (Render).
#
# Build em duas etapas: o Maven compila com JDK 21 e a imagem final leva so o
# JRE e o jar — sem codigo-fonte, sem Maven, sem cache de dependencias.
#
# Usa o Maven da imagem oficial em vez do ./mvnw: o wrapper vem do checkout
# Windows (CRLF, sem bit de execucao) e falharia num container Linux.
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

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S terapia && adduser -S -G terapia -u 10001 terapia
COPY --from=build /build/target/*.jar app.jar
USER terapia

# Perfil de producao por padrao: sem as variaveis obrigatorias (JWT_SECRET,
# DB_*, CORS_ALLOWED_ORIGINS) a aplicacao recusa subir, em vez de subir com
# credencial de desenvolvimento.
ENV SPRING_PROFILES_ACTIVE=prod

# Plano do Render tem 512 MB. MaxRAMPercentage faz o heap respeitar o limite
# do container (e nao a RAM da maquina); SerialGC e o coletor de menor
# overhead para heap pequeno e 1 CPU. Em OOM, melhor morrer e o Render
# reiniciar do que seguir num estado degradado.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"

# A porta vem do application.yml: SERVER_PORT, senao PORT (injetada pelo
# Render), senao 8082. EXPOSE e so documentacao.
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
