# A pretended server: the same system and the same restic as the real one.
FROM docker:29-cli AS docker
FROM ubuntu:26.04
RUN apt-get update -qq && apt-get install -y -qq bsdextrautils curl jq restic >/dev/null
COPY --from=docker /usr/local/bin/docker /usr/local/bin/docker
COPY --from=docker /usr/local/libexec/docker/cli-plugins/docker-compose /usr/local/libexec/docker/cli-plugins/docker-compose
COPY backup/viv-backup /usr/local/sbin/viv-backup
COPY backup/install backup/viv-backup backup/viv-backup.service backup/viv-backup.timer /install/
COPY backup/test/docker-compose.yml /opt/andrtc_backend/docker-compose.yml
COPY backup/README.md backup/test/scenario src/main/resources/schema-mysql.sql /test/
