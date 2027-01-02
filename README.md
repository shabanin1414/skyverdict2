# SkyVerdict — Minecraft Forge 1.20.1

Версия мода: **10.0.0**

## Сборка на GitHub

Workflow `.github/workflows/build.yml` собирает мод прямо из исходников репозитория (`src/`, `build.gradle`) при каждом push и по кнопке Run workflow.

1. Открой вкладку **Actions**.
2. Выбери последний успешный запуск **Build Minecraft Forge mod**.
3. Скачай артефакт **skyverdict-forge-1.20.1-10.0.0** — внутри `skyverdict-forge-1.20.1-10.0.0.jar`.

## Локальная сборка

Нужны JDK 17 и Gradle 8.8:

```powershell
gradle --no-daemon build
```

JAR появится в `build/libs/`.

Minecraft 1.20.1, Forge 47.3.0, Java 17.
