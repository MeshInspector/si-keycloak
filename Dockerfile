ARG KEYCLOAK_VERSION=26.8.2

FROM gradle:8.13-jdk21 AS jar
WORKDIR /workspace
COPY settings.gradle.kts build.gradle.kts gradle.properties ./
COPY src ./src
RUN gradle --no-daemon shadowJar

FROM quay.io/keycloak/keycloak:${KEYCLOAK_VERSION} AS builder
COPY --from=jar /workspace/build/libs/smileinspector-keycloak-extensions-*.jar /opt/keycloak/providers/
# ECS starts without --optimized and rebuilds from its environment, dropping this: containers.json sets it again.
RUN /opt/keycloak/bin/kc.sh build --db=postgres --spi-email-template--provider=si-freemarker

FROM quay.io/keycloak/keycloak:${KEYCLOAK_VERSION}
COPY --from=builder /opt/keycloak/ /opt/keycloak/
ENTRYPOINT ["/opt/keycloak/bin/kc.sh"]
CMD ["start"]
