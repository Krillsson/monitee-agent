#
# Custom base image for jib with systemd and smartctl installed
#
# Built and pushed by .github/workflows/base-image.yml as krillsson/openjdk21-ubuntu-systemd:<first 12 of sha256sum Dockerfile>
FROM eclipse-temurin:21-jre-noble

RUN apt-get update && apt-get -qq -y install systemd -y --no-install-recommends \
    systemd \
    curl \
    nut \
    smartmontools \
    pciutils \
    iputils-ping \
    libjemalloc2
