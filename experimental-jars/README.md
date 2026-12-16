# Изолированные испытания: сборки под ядро PNX 1.26.70

Эти две сборки предназначены для изолированных испытаний и НЕ являются
готовой заменой WorldGuard: непокрытые пути ядра (раздатчики, часть физики,
события, которые ядро создаёт, но не отправляет) остаются незащищёнными и
перечислены в `../region-guard/README.md` и `../region-guard/NEW-CORE-AUDIT.md`.
Используйте их только вместе.

Проверено на данном ядре (SHA-256
`c67ded7cb94b015a2c49b15e0f6147c7c78183f11a019a21d8935bc5b469201e`,
Minecraft BE 1.26.70, классы v69):

* компиляция обоих плагинов против нового JAR — прошла;
* изолированный сервер Java 25, заглушка игрока, без Bedrock-клиента —
  `SERVER_SMOKE_PASSED`: события игроков (ломание, установка,
  взаимодействие, ведра, вход/выход, взрывы, воронки) и сценарии
  атомарности FastEdit (отказ целиком, атомарные undo/redo, откат при
  отказе в записи, отклонённый undo с сохранением истории);
* новый батч (2026-12): 13 команд FastEdit (`//line`, `//hollow`,
  `//overlay`, `//faces`, `//center`, `//shift`, `//contract`, `//drain`,
  `//fill`, `//fixwater`, `//fixlava`, `//ex`, `//butcher`) и 6 флагов
  RegionGuard (`item-pickup`, `item-drop`, `lighter`, `vehicle-destroy`,
  `other-explosion`, `piston-move`) + `/rg flags` — юнит-тесты событий
  (подбор/выброс, кремень, чужой взрыв, поршень с allow) прошли, smoke
  повторно `SERVER_SMOKE_PASSED`;
* прогон **без** `--add-opens=java.base/java.lang=ALL-UNNAMED` —
  `SERVER_SMOKE_PASSED`: обработчики регистрируются через `EventBridge`
  (без `PluginManager.registerEvents`, который на Java 17+ падает без
  этого флага). A/B на одном ядре: старые JAR без флага — ошибка
  `ClassLoader.defineClass` и обработчики не регистрируются, новые —
  `SERVER_SMOKE_PASSED`;
* юнит-тесты модели, хранилища, выделения, контракта проверок, атомарной
  истории и обработчиков событий — прошли.

Не проверялось: живые Bedrock-клиенты, кисти, потоковые вставки вживую,
непроизводственные пути механик ядра.

* `FastEdit-1.3.2-protected-experimental.jar` — модифицированный FastEdit с
  атомарными правками (все-или-ничего, предварительная проверка, откат,
  атомарные undo/redo). Без зарегистрированного обязательного guard (его
  регистрирует RegionGuard) блокирует редактирование.
* `RegionGuard-0.1.0-experimental.jar` — защита регионов, **включён по
  умолчанию**; `allow-experimental: false` в `config.yml` отключает плагин.

Запуск: оба JAR в `plugins/` изолированного сервера. Плагины собраны под
**Java 21** (байткод major 65 — 94/94 классов FastEdit, 30/30 RegionGuard)
и запускаются на Java 21 и 25; какая версия Java нужна — решает ядро
(`3.0.8-SNAPSHOT` — хватает Java 21; ядро `c67ded7c…` с классами v69 —
Java 25). JVM-флаг
`--add-opens` этим плагинам не нужен (сборка с `EventBridge`). Сторонним
плагинам (LuckPerms, LlamaEconomy и т.п.) он может всё ещё требоваться —
см. `SETUP-RU.md`. Тулчейн сборки без установки JDK — `../tools/bin/`.


## DonateCase 1.0.0

Отдельный плагин донат-кейсов: `/donatecase create <название>` смотря на
блок → `/donatecase add` (предмет в руке) или `/donatecase addcmd <кейс> <вес>
<команда>` (награды-команды, `%player%`, поле `name` — красивое имя в сообщениях
вместо `cmd: ...`) → правый клик открывает, левый клик показывает превью наград
с шансами. 10 анимаций (circle, fireworks, hearts, portal, snow, roulette,
helix, fountain, **chests** — 4 сундука, игрок выбирает, none), поле `display`
у кейса («открыл кейс с донатом»), **виртуальные ключи** (`keys.enabled/require`,
`/donatecase key [give|take …]`, keys.yml, счётчик в персональной голограмме),
голограмма над кейсом, подсказки команд, `/donatecase reload` перечитывает
config, **cases/*.yml и keys.yml** без рестарта и отвечает статусом
(версия, число кейсов, режим ключей; ошибка YAML — явное сообщение, старые
настройки остаются). Файлы: `config.yml`, `history.log`, `keys.yml`,
`cases/*.yml` (папка создаётся пустой — готовых кейсов в джаре нет).
Полное руководство: `DonateCase-RU.md`.
Проверено: юнит-тесты ядра (включая keys/display) + smoke на реальном сервере
без `--add-opens` (`DonateCase ready: 0 case(s)`, сгенерированный config
содержит keys/choice-timeout/new messages).
Не проверялось на живом Bedrock-клиенте: анимации (включая chests), голограмма
и её персональный счётчик ключей, виртуальные ключи в игре, подсказки.

SHA-256 DonateCase:
```
6ffdd144c54c92786c0ef67fd99f3e5dc3caa28f76695875bcd8a51eddfe7305  DonateCase-1.0.0.jar
```

SHA-256:

```
50b244be5b561998f5b11c053cee6366edbad11f6812b438b036c95d18182d95  FastEdit-1.3.2-protected-experimental.jar
7a378ce1ece903ce37571b0f539f7844c6f3c9289abb4a86ef67d308dabe5ea0  RegionGuard-0.1.0-experimental.jar
```
