# Как писать плагины для этого ядра (PowerNukkitX 3.0.6 / api 3.0.6) — рабочая инструкция

Коротко и по делу: чтобы плагин **реально заработал на сервере**. Референс —
рабочий плагин DonateCase в этом репо (`donate-case/`): его файлы можно
копировать как образец.

## 1. Главные правила новой системы (без этого не будет работать)

1. **НИКОГДА не вызывать `PluginManager.registerEvents(Listener, Plugin)`.**
   Он создаёт класс обработчика через `ClassLoader.defineClass`, что на
   Java 17+ падает без флага `--add-opens java.base/java.lang=ALL-UNNAMED`,
   а панели хостинга часто не дают менять запуск сервера.
2. **Регистрация событий — только через `EventBridge.register(this, listener)`**
   (класс скопирован в проект, см. §3). Он зовёт
   `PluginManager.registerEvent(...)` по одному методу — без defineClass,
   без `--add-opens`, без java-агентов.
3. Никаких `--add-opens`, javaagent и теневых библиотек (snakeyaml, netty,
   log4j **уже есть в серверном jar** — свой не паковать, будут конфликты).
4. Сборка против серверного jar: `javac -cp powernukkitx.jar ...` + `jar`.
   Ядро собрано под **Java 25 (classfile v69)** — нужен JDK 25
   (либо ECJ, как в `tools/` этого репо; обычный javac 21 jar ядра не прочитает).

## 2. Каркас плагина

Структура:

```
myplugin/
  src/main/java/dev/kubix/myplugin/
    MyPlugin.java        # extends PluginBase
    MyListener.java      # implements Listener, методы @EventHandler
    EventBridge.java     # копия из donate-case (см. §3)
  src/main/resources/
    plugin.yml
```

`plugin.yml` (минимум):

```yaml
name: MyPlugin
main: dev.kubix.myplugin.MyPlugin
version: 1.0.0
api: [3.0.6]
description: "Что делает плагин"
commands:
  mycmd:
    description: Моя команда
    permission: mycmd.admin
permissions:
  mycmd.admin:
    description: Админ-команда
    default: op
```

Класс плагина:

```java
package dev.kubix.myplugin;

import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.plugin.PluginBase;

public class MyPlugin extends PluginBase {
    @Override
    public void onEnable() {
        try {
            // 1) события — ТОЛЬКО EventBridge
            EventBridge.register(this, new MyListener(this));
            // 2) команда: имя из plugin.yml -> onCommand (см. §4)
            // 3) конфиг: getConfig() сам читает config.yml плагина
            getLogger().info("MyPlugin ready");
        } catch (Exception | LinkageError error) {
            getLogger().critical("MyPlugin startup failed", error);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        // снять таски, закрыть ресурсы
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("mycmd.admin")) {
            sender.sendMessage("§cНет прав.");
            return true;
        }
        sender.sendMessage("§aАргументов: " + args.length);
        return true;
    }
}
```

## 3. События: EventBridge (обязательный файл)

Скопируй в свой проект `donate-case/src/main/java/dev/kubix/donatecase/EventBridge.java`
и помени `package`. Он публично-доступен в репо; назначение — регистрация
каждого `@EventHandler`-метода через `PluginManager.registerEvent` (приоритеты
и `ignoreCancelled` работают — фильтр отмены в `RegisteredListener`).
В лог при загрузке пишется `Event handlers registered: N` — **N должно быть
больше нуля**, иначе события не подключены.

Листенер:

```java
package dev.kubix.myplugin;

import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.player.PlayerInteractEvent;
import org.powernukkitx.Player;

public class MyListener implements Listener {
    private final MyPlugin plugin;

    public MyListener(MyPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (player == null) return;
        // отмена ванильного поведения:
        event.setCancelled(true);
        player.sendMessage("§eКлик!");
    }
}
```

Правила: метод — **ровно один параметр**-тип события (наследник
`org.powernukkitx.event.Event`), иначе EventBridge его пропустит с предупреждением
в консоли. Имена событий смотри в javap/IDE по пакетам
`org.powernukkitx.event.*` (player, block, entity, …).

## 4. Команды

- из `plugin.yml` → `onCommand(sender, command, label, args)` в классе плагина
  (см. §2); разбор аргументов выноси в отдельный класс-помощник (как
  `DonateCaseCommand`).
- права: `permission` в plugin.yml + `sender.hasPermission(...)` в коде.
- **Подсказки в клиенте Bedrock** (вместо `[args: text]`) — после загрузки
  подменять перегрузки команды:

```java
Command target = getServer().getCommandMap().getCommand("mycmd");
if (target != null) {
    Map<String, CommandParameter[]> overloads = new LinkedHashMap<>();
    overloads.put("go", new CommandParameter[]{
            CommandParameter.newEnum("action", false, "go"),
            CommandParameter.newType("count", false, CommandParamType.INT)});
    target.setCommandParameters(overloads);
}
```

(`CommandParameter` — `org.powernukkitx.command.data.CommandParameter`,
`CommandParamType` — `org.cloudburstmc.protocol.bedrock.data.command.CommandParamType`;
типы: `INT`, `ID`, `MESSAGE`, `POSITION`, … — `TARGET` в этом ядре НЕТ,
для имени игрока используй `ID`.)

## 5. Конфиги и данные

- `getConfig()` / `reloadConfig()` — работает с `config.yml` в
  `plugins/MyPlugin/`; `getConfig().getString("path", default)`,
  `getBoolean`, `getInt`.
- Свои файлы: `getDataFolder().toPath()` + `java.nio.file.Files`.
- YAML-данные: `org.yaml.snakeyaml.Yaml` — **из серверного jar**, свой не паковать.
- Хранилище «файл ↔ объекты» — по образцу
  `donate-case/.../core/CaseRepository.java` (читает/пишет, пропускает битые
  файлы, не роняет плагин).
- `/mycmd reload` = `reloadConfig()` + перечитать свои файлы + пересобрать
  состояние; в ответе пиши, что именно перечитано (см. reload DonateCase).

## 6. Часто нужный API (всё из `org.powernukkitx.*`)

| Что | Как |
|---|---|
| Игрок | `org.powernukkitx.Player` — `sendMessage` (§-коды), `getName`, `getUniqueId`, `getInventory`, `getLevel`, `isOnline` |
| Мир/блоки | `org.powernukkitx.level.Level` — `getServer().getLevelByName("world")`, `level.getBlock(pos)`, `level.setBlock(pos, Block.get(BlockID.CHEST, level, x, y, z))`, `Block.get(String, Level, x, y, z)`, `org.powernukkitx.block.BlockID` |
| Позиции | `org.powernukkitx.level.Position` / `Location` (x/y/z + level) |
| Предметы | `org.powernukkitx.item.Item.get(id, meta, count)`; выдача `player.getInventory().addItem(item)`, наземно `level.dropItem(...)` |
| Звук | `level.addSound(position, "random.pop", 1f, 1f)` |
| Частицы | `org.powernukkitx.level.particle.*` (FlameParticle, ExplodeParticle, FloatingTextParticle — текст над блоком, …); `level.addParticle(p)` / `addParticle(p, viewer)` — только этому игроку |
| Таски | `getServer().getScheduler().scheduleRepeatingTask(plugin, runnable, ticks)`, `scheduleDelayedTask(plugin, runnable, ticks)`; отмена: `cancelTask(plugin)` |
| История/лог | `getLogger().info/warning/error/critical(msg[, throwable])` |

## 7. Сборка и установка

Сборка (как `donate-case/build-local.sh`):

```sh
PNX_JAR=/путь/к/powernukkitx.jar
find src/main/java -name '*.java' > sources.txt
javac --release 21 -encoding UTF-8 -cp "$PNX_JAR" -d classes @sources.txt
cp -R src/main/resources/. classes/
jar --create --file build/MyPlugin-1.0.0.jar -C classes .
```

(В этом репо javac заменён на ECJ-шим из `tools/bin` — там же пример;
`--release 21` отдаёт классы под Java 21+, само ядро это читает.)

Установка на сервер:

1. jar → `plugins/`;
2. `/plugman load MyPlugin` (замену jar: сначала `/plugman unload MyPlugin`,
   иначе файл не перезапишется);
3. проверить консоль: `Loading MyPlugin v…`, `Event handlers registered: N`,
   `MyPlugin ready`, в `plugins` — версия твоя;
4. правки config.yml → команда reload плагина (рестарт не нужен).

## 8. Чек-лист «не работает» — проверь по порядку

1. Используешь `PluginManager.registerEvents`? → замени на EventBridge
   (симптом: ошибки defineClass / add-opens либо события молча не приходят).
2. `Event handlers registered: 0`? → у метода не тот параметр-событие или нет
   аннотации `@EventHandler` (метод должен быть public, ровно 1 параметр).
3. `main` в plugin.yml совпадает с полным именем класса? `api: [3.0.6]` стоит?
4. Команда не реагирует → нет `onCommand` или нет блока `commands:` в plugin.yml.
5. Нет прав → `permissions:` + `hasPermission`; `default: op` для админских.
6. Смотри консоль: `critical`/`warning` при старте — там первопричина.
7. Событие приходит, но «поведение ванили» побеждает → `event.setCancelled(true)`
   и `ignoreCancelled = true` у соседних обработчиков (порядок: HIGH у тебя).
8. После замены jar — `unload` → копия → `load`, иначе работает старый код.

## 9. Готовые образцы в этом репо

- `donate-case/src/main/java/dev/kubix/donatecase/EventBridge.java` — мост событий.
- `.../DonateCasePlugin.java` — каркас: onEnable с try/catch, config, таски,
  голограммы, reload со статусом, onDisable с уборкой.
- `.../CaseListener.java` — отмена кликов/лома, приоритеты.
- `.../DonateCaseCommand.java` — команды + Bedrock-подсказки (hints).
- `donate-case/src/main/resources/plugin.yml` — эталон plugin.yml.
- `donate-case/build-local.sh` — сборка; `donate-case/test.sh` — тесты ядра
  без сервера (чистая логика отдельно от PNX — так и пиши: ядро без PNX-классов
  покрывается тестами, обвязка — тонкая).
