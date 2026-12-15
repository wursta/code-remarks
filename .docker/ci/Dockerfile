FROM ubuntu:24.04

RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        ca-certificates curl fontconfig git libfreetype6 libxi6 libxrender1 libxtst6 make unzip \
    && rm -rf /var/lib/apt/lists/*

# Keep the IDE version and its official archive checksum together when updating.
RUN curl --fail --location --retry 3 \
        https://download.jetbrains.com/webide/PhpStorm-2026.1.tar.gz \
        --output /tmp/phpstorm.tar.gz \
    && echo '3a949cfd78389d687d5d1a5537c14b695d46c33f246ccf92f56564dbb8c9ee06  /tmp/phpstorm.tar.gz' | sha256sum --check - \
    && mkdir -p /opt/phpstorm \
    && tar -xzf /tmp/phpstorm.tar.gz --strip-components=1 -C /opt/phpstorm \
    && rm /tmp/phpstorm.tar.gz

ENV IDE_PATH=/opt/phpstorm \
    JAVA_HOME=/opt/phpstorm/jbr \
    GRADLE_USER_HOME=/gradle \
    HOME=/tmp
ENV PATH="${JAVA_HOME}/bin:${PATH}"

WORKDIR /workspace
CMD ["make", "build", "AI=1"]
