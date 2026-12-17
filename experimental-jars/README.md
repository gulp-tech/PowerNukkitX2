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
  Декабрь 2026: `//set` принимает все блоки — числовые legacy-id
  (`//set 0`, `//set 41`, `//set 255`), алиасы (`grass`, `stonebrick`,
  `concrete`) и modern id, включая веса (`50%0,50%stone`); лимит одной
  операции `max-blocks-per-operation` в `config.yml` (по умолчанию
  3 000 000 — `//set`/`//stack`/`//paste` сверх лимита дают отказ с
  сообщением вместо лагов; `0` — без лимита).
  Полнота WorldEdit (+28 команд, видны только при праве `fastedit.use`,
  default: op): `//pos`, `//expandwand`, `//outset`, `//inset`, `//volume`,
  `//count`, `//chunkinfo`, `//clearhistory`, `//hcyl`, `//hpyramid`, `//mix`,
  `//replaceabove`, `//replacebelow`, `//replacenear`, `//snow`, `//thaw`,
  `//green`, `//setbiome`, `//jumpto`, `//thru`, `//up`, `//ascend`,
  `//descend`, `//ceil`, `//unstuck`, `//calc`, `//load`, `//save`.
  Без WorldEdit-движка (не вошли осознанно): `//curve`, `//smooth`,
  `//deform`, `//gen`, `//noise`, `//forest`/`//forestgen`, `//pumpkin`,
  `//gmask` (маска есть у кисти — `//mask`), `//sel` вне cuboid.
* `RegionGuard-0.1.0-experimental.jar` — защита регионов, включена по
  умолчанию; `allow-experimental: false` в `config.yml` отключает плагин.
  В эту сборку добавлены приваты блоками. Настройки типов, радиусов, прочности
  и голограмм находятся в `plugins/RegionGuard/block-claims.yml`; подробности
  и ограничения — в `region-guard/README.md`. Заменять существующий JAR, а не
  ставить второй экземпляр.

Запуск: оба JAR в `plugins/` изолированного сервера. Плагины собраны под
**Java 21** (байткод major 65)
и запускаются на Java 21 и 25; какая версия Java нужна — решает ядро
(`3.0.8-SNAPSHOT` — хватает Java 21; ядро `c67ded7c…` с классами v69 —
Java 25). JVM-флаг
`--add-opens` этим плагинам не нужен (сборка с `EventBridge`). Сторонним
плагинам (LuckPerms, LlamaEconomy и т.п.) он может всё ещё требоваться —
см. `SETUP-RU.md`. Тулчейн сборки без установки JDK — `../tools/bin/`.


SHA-256:

```
b68766e1e15e60c6a3181115ccbfe3e7372867b6e7902cc770b16641c030dd17  FastEdit-1.3.2-protected-experimental.jar
d68ea0acb191907e4e2c49b798320469330e58d0e3c47e6b28ea930ebf806ea2  RegionGuard-0.1.0-experimental.jar
```
