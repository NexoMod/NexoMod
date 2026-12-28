# Nexo

In-game friend list for Minecraft Java 26.1.2 (Fabric).

## Build
`./gradlew build` (Java 25). The jar appears in `build/libs/`.
Release jars are built by GitHub Actions.

## Third-party files
- e4all 3.0.0 (MIT): https://github.com/Synquox/e4all and https://modrinth.com/mod/e4all
  Bundled unmodified. It contains the native libraries. Downloaded at build time and verified by SHA-512.
- Twemoji graphics (CC-BY 4.0): https://github.com/jdecked/twemoji

## Server
`server/` holds the Cloudflare Worker and the mail script. Secrets are replaced with placeholders.
