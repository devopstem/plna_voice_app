# plna voice (Android)

Пульт для Daemon на ПК. Package `com.daemon.remote`, лаунчер **plna voice**, API **0.2.0**.

Документация ядра: соседний репозиторий `plna_voice` → `docs/ANDROID.md`, `CHANGELOG.md`.

## Сборка

```bash
./gradlew :app:assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

## Настройка

1. На ПК: Daemon слушает `0.0.0.0:9090` (systemd user-сервис или вручную).
2. В приложении ⚙: IP ПК, порт `9090`, токен.
3. Опционально: «Слушать Деймон в фоне» + батарея без ограничений.

## Фичи 0.2.0

- glass UI / орб-микрофон / тёмная тема / брендинг
- TCP protocol v1
- wake-слово через FGS
- мужской RU TTS (если голос доступен в системе)
