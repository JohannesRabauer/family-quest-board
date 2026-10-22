# Runtime image for the Raspberry Pi (linux/arm64) and x86 alike.
# Build the app first (./mvnw.cmd package), then the image; see docs/DEPLOYMENT.md.
FROM eclipse-temurin:21-jre

ENV LANG=C.UTF-8 \
    TZ=Europe/Berlin \
    FAMILY_DATA_DIR=/data \
    FAMILY_BACKUP_DIR=/backups \
    JAVA_OPTS="-Xmx256m -Xss512k -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:MaxMetaspaceSize=160m"

WORKDIR /app
COPY target/quarkus-app/lib/ /app/lib/
COPY target/quarkus-app/*.jar /app/
COPY target/quarkus-app/app/ /app/app/
COPY target/quarkus-app/quarkus/ /app/quarkus/

RUN mkdir -p /data /backups && chmod 777 /data /backups

USER 1000
EXPOSE 8080
VOLUME ["/data", "/backups"]

HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
  CMD curl -fsS http://localhost:8080/q/health/ready || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Djava.util.logging.manager=org.jboss.logmanager.LogManager -jar /app/quarkus-run.jar"]
