# syntax=docker/dockerfile:1
# Imagen de CRECONF para la nube (Render): frontend + backend en un solo jar.
#   docker build -t creconf .
# La configuracion llega por variables de entorno (ver .env.example).

# ---------- Etapa 1: construccion (JDK 21 + Maven) ----------
FROM maven:3.10.0-eclipse-temurin-27 AS construccion
WORKDIR /proyecto

COPY pom.xml .
COPY backend/pom.xml backend/pom.xml
COPY frontend/pom.xml frontend/pom.xml
COPY backend/src backend/src
COPY frontend/src frontend/src

# El perfil "production" genera el bundle optimizado de Vaadin (descarga Node la
# primera vez). Las pruebas no corren aqui: las corre GitHub Actions.
# La cache guarda las dependencias de Maven y el Node de Vaadin entre construcciones.
RUN --mount=type=cache,target=/root/.m2 \
    --mount=type=cache,target=/root/.vaadin \
    mvn -B -q -Pproduction -pl frontend -am package -DskipTests \
    && cp frontend/target/frontend-*.jar /proyecto/app.jar
# El jar se desempaqueta (app.jar liviano + carpeta lib): asi Spring Boot arranca mas rapido.
RUN java -Djarmode=tools -jar app.jar extract --destination /proyecto/app

# ---------- Etapa 2: ejecucion (solo JRE 21) ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Usuario sin privilegios
RUN addgroup -S creconf && adduser -S creconf -G creconf
COPY --from=construccion --chown=creconf:creconf /proyecto/app/ ./
USER creconf

# JVM ajustada para un contenedor de 512 MB (plan gratis de Render):
# la memoria de Java (heap) usa hasta la mitad y el resto queda para clases,
# hilos y memoria nativa. Se puede cambiar con la variable JAVA_OPTS.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=50 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k -XX:MaxMetaspaceSize=160m -XX:ReservedCodeCacheSize=48m -XX:+ExitOnOutOfMemoryError" \
    TZ=America/La_Paz

EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
