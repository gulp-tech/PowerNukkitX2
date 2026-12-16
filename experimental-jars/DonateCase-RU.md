# Kubix DonateCase v2 — инструкция (RU)

**JAR:** `DonateCase-1.0.0.jar` (sha256 `933ee48cbc00a55f7e63b065ed9ba2b1b6107834ef2f2145d7f819fe89a415dd`)
**Совместимость:** ядро PowerNukkitX (в проекте — PNX 26.70), без Java-агентов и `--add-opens`.

Донат-кейсы на **любом блоке**: награды-предметы и награды-команды (например, от LuckPerms),
анимации открытия на выбор, голограмма над кейсом, полностью редактируемые сообщения,
история открытий. Данные живут в `plugins/DonateCase/` (config.yml, history.log,
папка cases/) — **базовые кейсы не поставляются**, cases/ пополняется только в игре.

## Установка (без перезапуска сервера)

1. Закиньте `DonateCase-1.0.0.jar` в `plugins/`.
2. `/plugman load DonateCase` — или перезапустите сервер.
3. Папка `plugins/DonateCase/` создаётся сама; config.yml — тоже (при первом старте).

Если DonateCase уже был установлен — замените jar; старые кейсы и история читаются как есть.

## Команды (все для ops / `donatecase.admin`)

| Команда | Что делает |
|---|---|
| `/donatecase create <название>` | кейс на блоке, куда смотрите (дальше 8 блоков) |
| `/donatecase add <название>` | +1 награда = **предмет в руке**; вес (шанс) — опционально: `/donatecase add <название> 10` |
| `/donatecase addcmd <название> <вес> <команда...>` | **награда-команда** (выполняется от консоли) |
| `/donatecase remove <название> <номер>` | удалить награду |
| `/donatecase delete <название>` | удалить кейс |
| `/donatecase list` / `info <название>` | список / подробности с шансами |
| `/donatecase anim <название> <тип\|default>` | анимация открытия этого кейса |
| `/donatecase hologram <название> <текст\|off\|default>` | голограмма над кейсом |
| `/donatecase history [кол-во]` | последние открытия (1–50) |
| `/donatecase reload` | перечитать config.yml |
| `/donatecase help` | список |

**Открытие:** правый клик по блоку-кейсу. Игрокам: `donatecase.use` (включён по умолчанию).

## Награды-команды (LuckPerms и не только)

`/donatecase addcmd vip 10 lp user %player% parent add vip`

- Выполняется **от консоли** в момент выдачи (сразу после анимации).
- Плейсхолдеры: `%player%` и `{player}` → ник игрока.
- Примеры: `lp user %player% parent add vip`, `lp user %player% setpermission ...`,
  `give %player% diamond 5`, любой другой console-командный плагин.
- Если команда упала — игрок видит `reward-failed`, детали в консоли.

## Анимации открытия

| Тип | Эффект |
|---|---|
| `circle` | кольцо из огня и искр, поднимается вверх (по умолчанию) |
| `fireworks` | взрыв → кольцо → сердечки |
| `hearts` | всплывающие сердечки и зелёные искры |
| `portal` | кольцо из «зачарований» |
| `none` | без анимации (выдача сразу) |

- Глобально: `animation.default` в config.yml; свой стиль кейсу: `/donatecase anim`.
- Общие выключатели: `particles: false` / `sounds: false` в config.yml.

## Голограмма над кейсом

- Плавающий текст над блоком кейса: глобально в `hologram.text` (есть плейсхолдер `{case}`),
  свой текст: `/donatecase hologram <кейс> §bПривет`; выключить: `... off`; вернуть к
  глобальной: `... default`.
- Текст меняется на лету (без пересоздания), виден игрокам в радиусе 32 блоков,
  обновляется каждые `hologram.interval` тиков.

## Config.yml

- `cooldown-seconds`, `particles`, `sounds`, `sound-open`, `sound-win`
- `animation.default` — `circle|fireworks|hearts|portal|none`
- `hologram.enabled/interval/text`
- `history-limit` — глубина history.log
- `messages.*` — **все** сообщения плагина, включая новые
  (`reward-added`, `anim-set`, `hologram-set`, `reward-failed`, `opened` и т.д.)
- Переживает обновления: новые ключи добавляются при `reload`

## Подсказки команды (hints)

После загрузки плагин подменяет Bedrock-перегрузки `/donatecase`: в клиенте
показываются реальные подкоманды, имена существующих кейсов, стили анимации
(вместо generic `[args: text]`). Обновляется после `create`/`delete` и
`reload`; для уже подключённых игроков пересылается сразу.

## Ограничения (честно)

- Смоук-проверка headless: загрузка плагина + конфиг + схема кейсов.
  Анимации, голограммы и клиентские подсказки требуют реального клиента —
  в headless их проверить нельзя (код собран против реальных API ядра).
- Голограмма опрашивает клиентов в радиусе 32 блоков — игрок далеко,
  текст не обновляется у него (стандарт для таких плагинов).
- Ванильная координатная `/fill` ядра не используется — см. §6 `SETUP-RU.md`:

```yaml
# пример: кейс vip с наградой-командой LuckPerms (создан в игре,
# файл cases/vip.yml выглядит так):
name: vip
world: world
x: 10
y: 64
z: 20
animation: fireworks
hologram: "§6VIP-кейс"
rewards:
- type: command
  command: lp user %player% parent add vip
  weight: 10
- type: item
  id: minecraft:diamond
  meta: 0
  count: 3
  name: ""
  weight: 90
```
