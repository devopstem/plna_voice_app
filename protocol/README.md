# Daemon Protocol (shared contract)

Общий контракт между **Daemon (C++ на ПК)** и **Android-пультом**.

Android **не** подключает весь C++ репозиторий. Только эту папку — как **git submodule**.

## Откуда берётся `skills.json`?

**Ниоткуда не скачивается.** Это наш allowlist-каталог:

1. Пишем skill в C++ (`src/skills/…`)
2. Добавляем id + фразы сюда
3. Android читает список для кнопок/подсказок

Готовые «пакеты команд из интернета» = чужой код с root-доступом. Нельзя.
Больше данных = больше **наших** skills (RAM, disk, browser, потом playerctl…).

Голос наружу (ПК говорит) — TTS в ядре (`--speak`), не в этом JSON.
Голос на телефоне — Android TTS по полю `message` из ответа daemon.

## Что внутри

| Файл | Зачем |
|------|--------|
| `VERSION` | semver API (`0.1.0`) — меняется при новых skills/полях |
| `PROTOCOL_VERSION` | integer wire-format (`1`) — ломающие изменения JSON |
| `skills.json` | каталог skills для UI телефона |
| `schema/v1/*.json` | JSON Schema |
| `kotlin/DaemonProtocol.kt` | константы + билдеры запросов для Android |

## Как Android видит обновления C++/API

1. На ПК обновили skills / протокол → bump `VERSION` / `PROTOCOL_VERSION` → commit в `protocol`.
2. На телефоне: `git submodule update --remote`
3. При коннекте Android шлёт `op=info` и сравнивает:
   - `protocol_version` с `DaemonProtocol.PROTOCOL_VERSION`
   - `daemon_version` с `DaemonProtocol.DAEMON_API_VERSION`
4. При mismatch — показать «обновите пульт / daemon».

Так телефон узнаёт об обновлениях **контракта**, не таская `src/`, PipeWire, CMake.

## Подключение как submodule (после GitHub)

### Вариант A (рекомендуется): отдельный репозиторий `daemon-protocol`

```bash
# один раз опубликовать только protocol/ (из корня daemon-репо):
git subtree split --prefix=protocol -b protocol-split
# создать на GitHub репо daemon-protocol и:
git push git@github.com:USER/daemon-protocol.git protocol-split:main
```

В Android-проекте:

```bash
git submodule add git@github.com:USER/daemon-protocol.git app/src/main/protocol
git submodule update --init --remote
```

Скопировать/подключить `kotlin/DaemonProtocol.kt` в app module (или symlink).

### Вариант B: sparse submodule всего daemon-репо

Тянет git history ядра — хуже. Используйте A.

## Локальная проверка совместимости

```bash
# daemon
./build/plna_voice --daemon --token=devsecret

# info
python3 - <<'PY'
import socket
s=socket.create_connection(("127.0.0.1",9090))
s.sendall(b'{"v":1,"token":"devsecret","op":"info"}\n')
print(s.recv(4096).decode())
PY
```
