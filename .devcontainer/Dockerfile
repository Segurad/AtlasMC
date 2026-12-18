FROM maven:3.10-eclipse-temurin-25

# tools used for diagnostics (jcmd/jfr ship with the JDK)
RUN apt-get update \
 && apt-get install -y --no-install-recommends git curl unzip mariadb-client \
 && rm -rf /var/lib/apt/lists/*

WORKDIR /workspace