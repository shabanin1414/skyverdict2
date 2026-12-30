# SkyVerdict — Minecraft Forge 1.20.1

## Build locally

Requirements: JDK 17 and Gradle 8.8.

Windows (PowerShell or CMD), from this project folder:

```powershell
gradle --no-daemon build
```

The mod JAR will be in `build/libs/`.

## Build on GitHub

Upload the project files to a GitHub repository. The workflow at `.github/workflows/build.yml` automatically builds the mod on pushes and pull requests. Open the repository's **Actions** tab, select the latest successful workflow run, and download the artifact named `skyverdict-forge-1.20.1`.

Minecraft target: 1.20.1, Forge 47.3.0, Java 17.
