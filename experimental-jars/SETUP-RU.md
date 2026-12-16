# RegionGuard + FastEdit: установка и настройка привата

Пошаговая инструкция для своего сервера на PowerNukkitX **1.26.70** (новое
ядро, классы v69). Оба плагина ставятся **вместе**: FastEdit без RegionGuard
блокирует любые правки, RegionGuard без FastEdit защищает только события
игроков, но не прямые записи.

## 1. Требования

* Ядро PowerNukkitX 1.26.70 (Minecraft BE 1.26.70) — сборки в этой папке
  собраны именно против него.
* **Java 21 или 25** — версию определяет ядро, сами плагины ни при чём:
  оба JAR собраны под **Java 21** (байткод major 65, проверено по всем
  классам: FastEdit 80/80, RegionGuard 30/30) и запускаются на Java 21
  и 25. Ваша сборка ядра `3.0.8-SNAPSHOT` (toolchain 21) работает на
  Java 21; проверенное нами ядро с SHA-256 `c67ded7c…` имеет классы
  v69 и требует Java 25 — ошибка `Unsupported class file major version`
  в этом случае идёт от ядра, не от плагинов.
* JVM-флаг `--add-opens=java.base/java.lang=ALL-UNNAMED` **для этих
  плагинов больше не нужен**: обработчики регистрируются через
  `EventBridge` (проверено: `SERVER_SMOKE_PASSED` без флага; те же JAR
  со старой регистрацией без флага падали с ошибкой `defineClass`).

Пример команды запуска:

```sh
java -jar powernukkitx.jar
```

Если команду запуска на панели изменить нельзя, а **сторонним** плагинам
(LuckPerms, LlamaEconomy, Holograms и т.п.) нужен `--add-opens` — добавьте
в панели переменную окружения:

```
JAVA_TOOL_OPTIONS=--add-opens=java.base/java.lang=ALL-UNNAMED
```

## 2. Установка

1. Скачайте оба JAR (см. ссылки в `README.md` этой папки) и положите в
   `plugins/`:
   * `FastEdit-1.3.2-protected-experimental.jar`
   * `RegionGuard-0.1.0-experimental.jar`
2. Запустите сервер. Порядок загрузки важен (RegionGuard зависит от FastEdit)
   — просто положите обе сборки, плагин сам дождётся зависимость.
3. Проверьте журнал — должны быть строки:

```
[FastEdit]: FastEdit ready ? //wand to start.
[RegionGuard]: RegionGuard active: player actions (events) and FastEdit writes are guarded. NOT covered: non-player mechanics (dispensers, physics updates) — see README.md.
```

4. Если у вас уже был `plugins/RegionGuard/config.yml` со старым
   `allow-experimental: false` — удалите файл (плагин включён по умолчанию)
   или поставьте `true`.

## 3. Первый приват за две минуты

По умолчанию **вне регионов** строить может любой, а **внутри только
owners/members** — то есть простое `define` уже даёт приват.

```
//wand                      ← выдать топорик выделения (право fastedit.use)
//pos1  ← первый угол территории
//pos2  ← второй угол
/rg define dom-ivan         ← создать регион (нужен op / regionguard.admin)
/rg addmember dom-ivan nick ← добавить друга (ник должен быть в сети)
```

Проверить: `/rg info dom-ivan`. Удалить: `/rg delete dom-ivan`.

**Если знаете координаты** — не нужно ходить по периметру: передайте углы
напрямую (новая возможность `//pos1`/`//pos2`, нужна эта сборка FastEdit):

```
//pos1 -487 -64 -526       ← первый угол: X Y Z (можно отрицательные)
//pos2 513 319 474         ← второй угол
/rg define my-base
```

Например, точка `(13, 79, -26)` с радиусом 500 блоков во все стороны — это
X от `-487` до `513`, Z от `-526` до `474`, по Y вся высота мира (`-64…319`).
Без аргументов команды работают как раньше и берут позицию вашего персонажа;
порядок `pos1`/`pos2` не важен.

> Важно: команды `/rg` доступны только `regionguard.admin` (по умолчанию op).
> Раздавать эту роль всем игрокам нельзя — она даёт полный контроль над
> ВСЕМИ регионами. Самообслуживание игроков (свой приват одной командой) в
> этой версии не предусмотрено — приваты заводит админ/модератор.

## 4. Как работает защита по умолчанию

| Место | Что разрешено |
|---|---|
| Вне регионов | всё (свободный мир) |
| В регионе без флагов | строить/ломать/кликать/открывать сундуки — только owners и members |
| Явный `deny` | запрещает **всех**, включая членов региона (кроме `regionguard.bypass`, по умолчанию у op) |
| Явный `allow` | разрешает всем, включая посторонних |
| Равный приоритет у двух регионов | побеждает `deny` |

Флаги ищутся по цепочке: конкретный флаг (`block-break`, `use`, …) →
`interact` → `build` → членство. Наследование от родительского региона:
`/rg setparent child parent`.

## 5. Рецепты флагов

**Закрытый спавн (заходить можно, ломать — нет):**

```
/rg define spawn
/rg flag spawn block-break deny
/rg flag spawn block-place deny
/rg flag spawn pvp deny
/rg flag spawn mob-spawning deny
/rg flag spawn mob-damage deny
/rg flag spawn greeting Добро пожаловать на спавн, {player}!
/rg flag spawn farewell Пока, {player}!
```

**Дом/участок (свои + друзья, анти-грифер):**

```
/rg define uchastok
/rg addmember uchastok друг
/rg flag uchastok creeper-explosion deny
/rg flag uchastok tnt deny
/rg flag uchastok fire-spread deny
/rg flag uchastok lava-fire deny
/rg flag uchastok water-flow deny
/rg flag uchastok chest-access deny     ← сундуки строго члены (уже по умолчанию, для явности)
```

**Магазин/склад (только персонал):**

```
/rg define market
/rg addmember market seller1         ← продавец-участник
/rg flag market use deny             ← правый клик по кнопкам/дверям/лавкам только члены
/rg flag market entry deny           ← вход только членам (deny перекрывает всех)
```

**Арена PvP:**

```
/rg define arena
/rg flag arena pvp allow
/rg flag arena block-break deny
```

**Полный список state-флагов:**
`build`, `block-break`, `block-place`, `interact`, `use`, `chest-access`,
`pvp`, `invincible`, `mob-spawning`, `mob-damage`, `creeper-explosion`, `tnt`,
`fire-spread`, `lava-fire`, `water-flow`, `lava-flow`, `entry`, `exit`,
`item-pickup`, `item-drop`, `lighter`, `vehicle-destroy`, `other-explosion`,
`piston-move`.
Текстовые: `greeting`, `farewell` (подстановки `{player}` / `%player%`,
`{region}`; `greeting` также при входе на сервер внутрь региона).
Синтаксис: `/rg flag <регион> <флаг> <allow|deny|unset>`.

Новые флаги (паритет с WorldGuard 7):

* `item-pickup`, `item-drop` — **по умолчанию разрешены**; `deny` запрещает
  подбирать/выбрасывать предметы в зоне (WG-семантика);
* `lighter` — кремень и огненный шар не зажигают в регионе без `allow`;
* `vehicle-destroy` — нельзя бить лодки и вагонетки;
* `other-explosion` — всё, что не крипер и не TNT (кровати, гасты, якоря);
* `piston-move` — поршни по умолчанию deny (как раньше), `allow` разрешает.

Посмотреть все флаги и значения региона: `/rg flags` и `/rg flags <id>`.

## 6. FastEdit (WorldEdit-часть)

Право: `fastedit.use` (по умолчанию — op). Выдать строителю:
`/lp user <ник> permission set fastedit.use true` (или ваш плагин прав).

Основные команды:

| Команда | Что делает |
|---|---|
| `//wand`, `//pos1`, `//pos2`, `//sel`, `//size` | выделение |
| `//set <блок>`, `//replace <а> <б>` | залить/заменить |
| `//line <блок> [толщина]` | линия от точки 1 к точке 2 (3D) |
| `//hollow [толщина] [блок]` | вырезать внутренность, оставив оболочку (по умолчанию air) |
| `//overlay <блок>`, `//faces <блок>`, `//center <блок>` | слой сверху, грани, центр выделения |
| `//cut`, `//copy`, `//paste` | вырезать/скопировать/вставить (большие вставки стримятся) |
| `//move <dx> <dy> <dz>` | сдвинуть выделение |
| `//shift <кол-во> <направление>` | сдвинуть выделение без блоков (up/down/north/south/east/west/me) |
| `//contract <кол-во> <направление>` | сузить выделение с одной стороны |
| `//expand` (и `//expand <кол-во> <направление>`) | расширить выделение |
| `//undo`, `//redo` (можно `//undo 3`) | история (целиком за шаг) |
| `//cyl`, `//sphere`, `//pyramid`, `//walls` | фигуры |
| `//drain <радиус>` | убрать связанную воду и лаву вокруг игрока |
| `//fill <блок> <радиус>` | залить связанный воздух вокруг игрока (заменяет ванильный `/fill` ядра PNX — в консоли при старте: «Replaced core command 'fill'») |
| `//fixwater <радиус>`, `//fixlava <радиус>` | текущую воду/лаву → неподвижную |
| `//ex <радиус>` | потушить огонь вокруг игрока |
| `//butcher <радиус>` | убить живые сущности вокруг игрока |
| `//schem save\|load\|list` | схематики (.mcstructure, .schem, .schematic) |
| `//mask`, `//brush`, `//inspect` | кисти и инспектор |

Поведение при защите (политика «все-или-ничего»):

* `edit rejected: N block(s) denied by edit protection (first at x,y,z) — nothing was changed`
  — хоть одна защищённая клетка в выделении → **правка не применяется вообще**;
* `edit aborted: … rolled back K block(s)` — отказ во время записи (регион
  появился между планированием и применением) → уже записанное **откатывается**;
* `undo rejected: … history kept` — откат попал под защиту → мир не тронут,
  история сохранена (снимете флаг — `//undo` сработает);
* `//undo`/`//redo` двигают структуру целиком, частичных состояний не бывает.

## 7. Шпаргалка /rg

```
/rg define <id>              создать из выделения (автор = владелец)
/rg redefine <id>            изменить границы по выделению
/rg delete <id>              удалить (сначала детей: setparent)
/rg info <id> / /rg list     просмотр
/rg addowner|removeowner <id> <игрок>
/rg addmember|removemember <id> <игрок>
/rg setpriority <id> <n>     приоритет (больше = выше)
/rg setparent <child> <parent>
/rg flag <id> <флаг> <allow|deny|unset>
/rg flags                     все известные флаги
/rg flags <id>                флаги конкретного региона
```

Игрока можно указывать по UUID или по точному имени **находящегося в сети**
игрока. Разрешения: `regionguard.admin` (команды, default op),
`regionguard.bypass` (обход проверок и entry/exit, default op).

## 8. Честные ограничения (прочитайте до эксплуатации)

* **Паритет с WorldGuard/WorldEdit неполный (честно).** WorldGuard 7 имеет
  ~103 флага и группы регионов (`-g all/members/owners/nonmembers/nonowners`) —
  у нас основные ~24 state-флага, **групп регионов нет**. WorldEdit-режимы
  выделения (`//sel poly/cyl/sphere/ellipsoid/convex`), `//curve`, `//forest`,
  `//stack` по копии и скрипты не реализованы — выделение только
  параллелепипед (`//wand`). Лимиты наших радиальных команд: `drain/fill/
  fixwater/fixlava/ex/butcher` — радиус ≤ 128, flood — до 200 000 блоков.
* **Не покрыто:** непроигранные механики ядра — раздатчики (dispenser/dropper
  ставят блоки и выдают предметы без событий), часть физики (магма и т.п.),
  пути, где ядро создаёт событие, но не отправляет его (ветка рыхлого снега
  у ведра, `BlockPlaceEvent` черепашьего яйца). Для **игрока** пробелы ведра
  и яйца закрываются флагом `use`/`interact` (pre-guard в `useItemOn`), но
  защиты в глубину нет.
* События `BlockChangeEvent` ядро отправляет **после** записи и не проверяет
  отмену — откатывать чужие (не-FastEdit) прямые записи этим событием нельзя.
* Проверялось на изолированном сервере заглушкой игрока (smoke
  `SERVER_SMOKE_PASSED`); живые Bedrock-клиенты, кисти и потоковые вставки
  вживую не тестировались.
* Прямые записи других плагинов RegionGuard не перехватывает — защищается
  только этот FastEdit и события игроков.

Подробности: `../region-guard/README.md`, `../region-guard/NEW-CORE-AUDIT.md`,
`../fastedit-protected/README.md`.

## 9. Если что-то не работает

| Симптом | Причина / решение |
|---|---|
| Плагин пишет, что выключен | старый `config.yml` с `allow-experimental: false` — удалите его |
| `//set` ничего не делает, «edit rejected» | выделение пересекает регион, где вам нельзя строить — снимите флаг/станьте членом/возьмите `regionguard.bypass` |
| Ошибка загрузки классов / NoSuchMethodError | не тот Java (нужен 25); ошибка `defineClass` / `InaccessibleObjectException` — от стороннего плагина: добавьте `JAVA_TOOL_OPTIONS=--add-opens=java.base/java.lang=ALL-UNNAMED` |
| `/rg` — «no permission» | нужен op или `regionguard.admin` |
| Регион не удаляется | сначала удалите дочерние регионы (`setparent`) |
| Регион пропал после рестарта | посмотрите `plugins/RegionGuard/regions.json` и журнал («Region save failed») |

## 10. Ссылки

* Файлы и SHA-256: `README.md` этой папки.
* Полная документация: `../region-guard/README.md` (флаги, покрытие, сборка),
  `../fastedit-protected/README.md` (атомарные правки).
* Аудит ядра 1.26.70: `../region-guard/NEW-CORE-AUDIT.md`.
