# AnomalySMP

Paper plugin project for the Anomaly PvP system described in the supplied specification.

## Build
Requires Java 21 and Maven 3.9+:
```bash
mvn clean package
```
The plugin JAR is written to `target/AnomalySMP.jar`.

## GitHub Actions build
Every push to `main` runs the Maven build. Download the generated JAR from the repository's **Actions** tab: open the latest **Build AnomalySMP** run and download the `AnomalySMP-plugin` artifact.

## Install
Put `AnomalySMP.jar` into the Paper server's `plugins` folder, start the server, then edit `plugins/AnomalySMP/config.yml`.

## Permissions
- `anomaly.use`: player Anomaly commands and abilities.
- `anomaly.admin`: administrative commands.

## Compatibility
Targets Paper 1.21.11 and Java 21. Vault is optional; economy-backed Trader purchases are disabled safely when no supported economy provider is present.
