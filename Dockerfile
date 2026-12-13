
# ============================================================
# ESTÁGIO 1 — BUILD MAVEN / JAVA 25
# ============================================================

FROM maven:3.9-eclipse-temurin-25 AS build

WORKDIR /app

# Copia o POM antes do código-fonte para aproveitar o cache.
COPY pom.xml ./

# Resolve antecipadamente as dependências Maven.
RUN mvn -B dependency:go-offline -Pprod

# Copia o código-fonte da aplicação.
COPY src ./src

# ============================================================
# METADADOS DA RELEASE
# ============================================================

# Argumentos recebidos do GitHub Actions.
ARG APP_VERSION
ARG APP_COMMIT
ARG APP_BUILD_TIME

# Impede a compilação sem os metadados obrigatórios.
RUN test -n "$APP_VERSION" && \
    test -n "$APP_COMMIT" && \
    test -n "$APP_BUILD_TIME"

# Compila a aplicação e incorpora os metadados ao JAR.
RUN mvn -B clean package \
    -DskipTests \
    -Pprod \
    -Dapp.release.version="$APP_VERSION" \
    -Dapp.git.commit="$APP_COMMIT" \
    -Dapp.build.time="$APP_BUILD_TIME"

# Valida se os metadados foram gerados corretamente.
RUN grep -Fx "build.image.version=$APP_VERSION" \
    target/classes/META-INF/build-info.properties && \
    grep -Fx "build.git.commit=$APP_COMMIT" \
    target/classes/META-INF/build-info.properties

# ============================================================
# ESTÁGIO 2 — RUNTIME JAVA 25
# ============================================================

FROM eclipse-temurin:25-jre-jammy AS production

# Recupera os argumentos no estágio final.
ARG APP_VERSION
ARG APP_COMMIT
ARG APP_BUILD_TIME

# Preserva a variável de ambiente existente.
ENV APP_VERSION=${APP_VERSION}

# Metadados padronizados OCI.
LABEL org.opencontainers.image.title="string-api" \
      org.opencontainers.image.description="String Tecnologia Backend" \
      org.opencontainers.image.version="${APP_VERSION}" \
      org.opencontainers.image.revision="${APP_COMMIT}" \
      org.opencontainers.image.created="${APP_BUILD_TIME}" \
      org.opencontainers.image.source="https://github.com/samuelmelo98/string-api"

WORKDIR /app

# Copia somente o artefato compilado.
COPY --from=build /app/target/*.jar app.jar

# ============================================================
# CONFIGURAÇÕES DE PRODUÇÃO
# ============================================================

ENV PLAYWRIGHT_BROWSERS_PATH=/ms-playwright
ENV SPRING_PROFILES_ACTIVE=prod

RUN mkdir -p /ms-playwright

EXPOSE 8080

# ============================================================
# INICIALIZAÇÃO DA JVM
# ============================================================

ENTRYPOINT ["java", \
    "-XX:+UseContainerSupport", \
    "-XX:MaxRAMPercentage=75", \
    "-jar", \
    "app.jar"]
