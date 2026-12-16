package dev.kubix.donatecase;

import dev.kubix.donatecase.core.CaseData;
import dev.kubix.donatecase.core.CaseRepository;
import dev.kubix.donatecase.core.HistoryLog;
import dev.kubix.donatecase.core.KeysStore;
import dev.kubix.donatecase.core.Reward;
import dev.kubix.donatecase.core.RewardPicker;
import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockID;
import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Location;
import org.powernukkitx.level.Position;
import org.powernukkitx.level.particle.CloudParticle;
import org.powernukkitx.level.particle.CriticalParticle;
import org.powernukkitx.level.particle.DustParticle;
import org.powernukkitx.level.particle.ElectricSparkParticle;
import org.powernukkitx.level.particle.EnchantmentTableParticle;
import org.powernukkitx.level.particle.ExplodeParticle;
import org.powernukkitx.level.particle.FloatingTextParticle;
import org.powernukkitx.level.particle.FlameParticle;
import org.powernukkitx.level.particle.HappyVillagerParticle;
import org.powernukkitx.level.particle.HeartParticle;
import org.powernukkitx.level.particle.WaterSplashParticle;
import org.powernukkitx.plugin.PluginBase;
import org.powernukkitx.scheduler.TaskHandler;
import org.powernukkitx.utils.Config;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Donate cases bound to blocks: {@code /donatecase create} while looking at a
 * block, rewards added in game, right-click opens with a configurable
 * animation, optional floating-text hologram above the case, and an open
 * history. Data lives in {@code plugins/DonateCase/}: config.yml,
 * history.log and cases/*.yml — the cases folder only ever contains cases
 * created in game.
 */
public final class DonateCasePlugin extends PluginBase {
    private CaseRepository repository;
    private HistoryLog history;
    private KeysStore keys;
    private DonateCaseCommand command;

    private int cooldownSeconds;
    private boolean particles;
    private boolean sounds;
    private String animationDefault;
    private String soundOpen;
    private String soundWin;
    private boolean hologramEnabled;
    private int hologramInterval;
    private String hologramText;
    private int historyLimit;
    private boolean keysEnabled;
    private boolean keysRequire;
    private int choiceTimeoutSeconds;

    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();
    /** Hologram particles keyed by {@code caseName + NUL + viewerUuid} (per-player text). */
    private final Map<String, FloatingTextParticle> holograms = new ConcurrentHashMap<>();
    private TaskHandler hologramTask;
    /** One active «4 chests» minigame at a time; others fall back to a normal animation. */
    private ChoiceGame choiceGame;

    /** Fallbacks for keys that an older config.yml on disk may not contain yet. */
    private static final Map<String, String> BUILTIN_MESSAGES = Map.of(
            "preview-head", "§eКейс {case} — награды и шансы:",
            "preview-entry", "§7{index}. {reward} — §e{chance}%",
            "choice-wait", "§6[Кейс] §r§eПоявились 4 сундука — выбери один! (§7{case}§e)",
            "no-key", "§6[Кейс] §r§cНет ключей от кейса {case}.",
            "key-given", "§6[Кейс] §r§aВыдано ключей: {count} × {case} → {player}",
            "key-taken", "§6[Кейс] §r§aСнято ключей: {count} × {case} → {player}",
            "key-own", "§6[Кейс] §r§7{case}: §f{count}",
            "key-none", "§6[Кейс] §r§7У тебя нет ключей.");
    private String msgTemplate(String key) {
        String text = getConfig().getString("messages." + key, null);
        if (text == null || text.isEmpty()) {
            text = BUILTIN_MESSAGES.getOrDefault(key, "§c[DonateCase] missing message: " + key);
        }
        return text;
    }

    /** Builds a message and substitutes {@code {placeholder}} pairs. */
    public String msg(String key, String... pairs) {
        String text = msgTemplate(key);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            text = text.replace("{" + pairs[i] + "}", pairs[i + 1]);
        }
        return text;
    }

    public CaseRepository cases() {
        return repository;
    }

    public HistoryLog history() {
        return history;
    }

    @Override
    public void onEnable() {
        try {
            saveDefaultConfig();
            Files.createDirectories(getDataFolder().toPath().resolve("cases"));
            repository = new CaseRepository(getDataFolder().toPath().resolve("cases"));
            CaseRepository.LoadResult loaded = repository.loadAll();
            for (String skipped : loaded.skipped) {
                getLogger().warning("Case file skipped (broken or invalid): " + skipped);
            }
            history = new HistoryLog(getDataFolder().toPath().resolve("history.log"));
            keys = new KeysStore(getDataFolder().toPath().resolve("keys.yml"));
            keys.load();
            loadSettings();
            history.trim(historyLimit);
            command = new DonateCaseCommand(this);
            EventBridge.register(this, new CaseListener(this));
            refreshHints();
            hologramTask = getServer().getScheduler().scheduleRepeatingTask(this,
                    this::updateHolograms, Math.max(10, hologramInterval));
            getLogger().info("DonateCase ready: " + loaded.loaded + " case(s) in "
                    + repository.directory() + ".");
        } catch (Exception | LinkageError error) {
            getLogger().critical("DonateCase startup failed", error);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (hologramTask != null) {
            getServer().getScheduler().cancelTask(this);
            hologramTask = null;
        }
        hideAllHolograms();
        // возвращаем временные сундуки активной мини-игры
        if (choiceGame != null) {
            restoreBlocks(choiceGame);
            choiceGame = null;
        }
    }

    /** Reads tuning keys from config.yml; called at enable and on {@code /donatecase reload}. */
    void loadSettings() {
        Config config = getConfig();
        cooldownSeconds = Math.max(0, config.getInt("cooldown-seconds", 3));
        particles = config.getBoolean("particles", true);
        sounds = config.getBoolean("sounds", true);
        animationDefault = config.getString("animation.default", "circle").toLowerCase(Locale.ROOT);
        soundOpen = config.getString("sound-open", "random.pop");
        soundWin = config.getString("sound-win", "random.levelup");
        hologramEnabled = config.getBoolean("hologram.enabled", true);
        hologramInterval = Math.max(10, config.getInt("hologram.interval", 20));
        hologramText = config.getString("hologram.text", "§6Кейс§r\n§eНажми, чтобы открыть");
        historyLimit = Math.max(10, config.getInt("history-limit", 2000));
        keysEnabled = config.getBoolean("keys.enabled", true);
        keysRequire = config.getBoolean("keys.require", true); // ключи обязательны, пока явно не отключены
        choiceTimeoutSeconds = Math.max(3, config.getInt("choice-timeout-seconds", 15));
    }

    /** Player-facing case name: {@code display} (e.g. «донат») when set, else the id. */
    String caseLabel(CaseData data) {
        return data.display != null && !data.display.isEmpty() ? data.display : data.name;
    }

    KeysStore keys() {
        return keys;
    }

    boolean keysRequire() {
        return keysRequire;
    }

    /** Перечитать keys.yml — правки руками применяются через /donatecase reload. */
    void reloadKeys() {
        try {
            keys.load();
        } catch (IOException e) {
            getLogger().error("keys.yml reload failed: " + e.getMessage());
        }
    }

    /** Rebuilds the Bedrock command overloads (hints) and pushes them to everyone online. */
    void refreshHints() {
        if (command == null) return;
        command.refreshHints();
        for (Player player : getServer().getOnlinePlayers().values()) {
            try {
                player.syncAvailableCommands();
            } catch (Throwable ignored) {
                // A failed resync only means stale hints until the next join.
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (this.command == null) {
            sender.sendMessage("§c[DonateCase] ещё не инициализирован.");
            return true;
        }
        return this.command.execute(sender, args);
    }

    // ------------------------------------------------------------------ open

    /** Opens a case for a player: cooldown → roll → animation → delivery. */
    void openCase(Player player, CaseData data) {
        long now = System.currentTimeMillis();
        if (cooldownSeconds > 0) {
            Long last = cooldowns.get(player.getUniqueId());
            if (last != null && now - last < cooldownSeconds * 1000L) {
                long left = (cooldownSeconds * 1000L - (now - last) + 999) / 1000;
                player.sendMessage(msg("cooldown", "seconds", String.valueOf(left)));
                return;
            }
        }
        if (data.rewards.isEmpty()) {
            player.sendMessage(msg("empty-case"));
            return;
        }

        // Виртуальные ключи (keys.require): без ключа открыть нельзя.
        // Проверяем ДО постановки в кулдаун — неудачная попытка его не сжигает.
        // Работает независимо от keys.enabled (enabled — только показ счётчика).
        if (keysRequire) {
            if (!keys.take(player.getName(), data.name, 1)) {
                player.sendMessage(msg("no-key", "case", caseLabel(data)));
                return;
            }
            try {
                keys.save();
            } catch (IOException e) {
                throw new IllegalArgumentException("keys.yml: " + e.getMessage(), e);
            }
        }
        cooldowns.put(player.getUniqueId(), now);

        Reward reward = RewardPicker.pick(data.rewards, ThreadLocalRandom.current());
        if (reward == null) {
            player.sendMessage(msg("empty-case"));
            return;
        }

        Level level = player.getLevel();
        if (sounds && !soundOpen.isEmpty()) {
            level.addSound(caseCenter(data, level), soundOpen, 1f, 1f);
        }
        String style = resolveAnimation(data);
        if ("chests".equals(style)) {
            if (startChoiceGame(player, data, reward)) return;
            style = "circle"; // места заняты/идёт чужая игра — обычная анимация вместо пустоты
        }
        playAnimation(style, level, data,
                () -> deliver(player, data, reward));
    }

    private String resolveAnimation(CaseData data) {
        String style = data.animation != null ? data.animation : animationDefault;
        style = style.toLowerCase(Locale.ROOT);
        return switch (style) {
            case "circle", "fireworks", "hearts", "portal", "snow", "roulette", "helix", "fountain", "chests" -> style;
            default -> "none";
        };
    }

    /**
     * Re-reads every case file from disk — {@code /donatecase reload} calls
     * this so hand-edited cases/*.yml apply without a server restart
     * (config reload alone does not touch case files).
     */
    /** @return сколько кейсов перечитано; -1 — ошибка чтения */
    int reloadCases() {
        try {
            CaseRepository.LoadResult loaded = repository.loadAll();
            for (String skipped : loaded.skipped) {
                getLogger().warning("Case file skipped on reload: " + skipped);
            }
            hideAllHolograms(); // rebuilt by the next hologram tick; removed cases vanish
            refreshHints();      // case-name enums in the client hints changed
            getLogger().info("Cases reloaded: " + loaded.loaded + ", skipped: " + loaded.skipped.size());
            return loaded.loaded;
        } catch (IOException error) {
            getLogger().error("Case reload failed: " + error.getMessage());
            return -1;
        }
    }

    /** Left-click preview: reward list with chances, without opening the case. */
    void preview(Player player, CaseData data) {
        if (data.rewards.isEmpty()) {
            player.sendMessage(msg("empty-case"));
            return;
        }
        player.sendMessage(msg("preview-head", "case", caseLabel(data)));
        long total = 0;
        for (Reward reward : data.rewards) total += reward.effectiveWeight();
        int index = 1;
        for (Reward reward : data.rewards) {
            double chance = reward.effectiveWeight() * 100.0 / total;
            player.sendMessage(msg("preview-entry",
                    "index", String.valueOf(index++),
                    "reward", reward.describe(),
                    "chance", String.format(Locale.ROOT, "%.1f", chance)));
        }
    }

    // -------------------------------------------------------------- delivery

    private void deliver(Player player, CaseData data, Reward reward) {
        Level level = caseLevel(data);
        if (level == null) level = player.getLevel();
        boolean online = player.isOnline();

        if (reward.isCommand()) {
            String line = reward.command
                    .replace("%player%", player.getName())
                    .replace("{player}", player.getName());
            try {
                getServer().executeCommand(getServer().getConsoleSender(), line);
            } catch (Throwable error) {
                getLogger().warning("Reward command failed (" + player.getName() + "): " + error.getMessage());
                if (online) player.sendMessage(msg("reward-failed"));
            }
        } else {
            Item item = Item.get(reward.id, reward.meta, Math.max(1, reward.count));
            if (reward.name != null && !reward.name.isEmpty()) item.setCustomName(reward.name);
            if (online) {
                Item[] leftover = player.getInventory().addItem(item);
                if (leftover.length > 0 && leftover[0] != null) level.dropItem(player, leftover[0]);
            } else {
                level.dropItem(caseCenter(data, level), item);
            }
        }

        try {
            history.append(Instant.now() + " | " + player.getName() + " | " + data.name + " | " + reward.describe());
        } catch (IOException error) {
            getLogger().warning("History append failed: " + error.getMessage());
        }

        Position center = caseCenter(data, level);
        if (sounds && !soundWin.isEmpty()) level.addSound(center, soundWin, 1f, 1.2f);
        if (online) {
            player.sendMessage(msg("opened",
                    "player", player.getName(),
                    "case", caseLabel(data),
                    "reward", reward.describe()));
        }
    }

    // ------------------------------------------------------------- animation

    private Position caseCenter(CaseData data, Level level) {
        return new Position(data.x + 0.5, data.y + 1.2, data.z + 0.5, level);
    }

    private Level caseLevel(CaseData data) {
        return getServer().getLevelByName(data.world);
    }

    /**
     * Plays a short particle show over the case, then runs {@code done} on the
     * main thread (the reward is delivered at the end of the animation).
     */
    private void playAnimation(String style, Level level, CaseData data, Runnable done) {
        if (!particles || "none".equals(style)) {
            done.run();
            return;
        }
        Position center = caseCenter(data, level);
        switch (style) {
            case "circle" -> {
                for (int step = 0; step <= 8; step++) {
                    int s = step;
                    delayed(2 * s, () -> ring(level, center, s, s % 2 == 0));
                }
                delayed(20, done);
            }
            case "fireworks" -> {
                delayed(0, () -> {
                    level.addParticle(new ExplodeParticle(center));
                    level.addParticle(new CloudParticle(center));
                });
                delayed(8, () -> ring(level, center, 4, true));
                delayed(16, () -> {
                    level.addParticle(new HeartParticle(above(center, 1.0)));
                    level.addParticle(new HappyVillagerParticle(above(center, 1.4)));
                });
                delayed(18, done);
            }
            case "hearts" -> {
                for (int step = 0; step <= 12; step += 6) {
                    int s = step;
                    delayed(s, () -> {
                        level.addParticle(new HeartParticle(above(center, 0.4 + s * 0.08)));
                        level.addParticle(new HappyVillagerParticle(above(center, 0.8 + s * 0.08)));
                    });
                }
                delayed(20, done);
            }
            case "portal" -> {
                for (int step = 0; step <= 6; step++) {
                    int s = step;
                    delayed(2 * s, () -> ring(level, center, s, false, true));
                }
                delayed(16, done);
            }
            case "snow" -> {
                // white falling dust drifting down over the case
                for (int step = 0; step <= 24; step++) {
                    int s = step;
                    delayed(s, () -> {
                        for (int i = 0; i < 3; i++) {
                            double ox = (ThreadLocalRandom.current().nextDouble() - 0.5) * 3.0;
                            double oz = (ThreadLocalRandom.current().nextDouble() - 0.5) * 3.0;
                            level.addParticle(new DustParticle(new Position(
                                    center.x + ox, center.y + 2.6 + ThreadLocalRandom.current().nextDouble(),
                                    center.z + oz, level), 255, 255, 255));
                        }
                    });
                }
                delayed(36, done);
            }
            case "roulette" -> {
                // vertical wheel: 8 sparks orbiting in an upright circle, flame head
                for (int step = 0; step <= 24; step++) {
                    int s = step;
                    delayed(s, () -> {
                        double phase = Math.toRadians(s * 15.0); // full turn in 24 ticks
                        for (int i = 0; i < 8; i++) {
                            double angle = phase + i * (Math.PI * 2 / 8);
                            Position p = new Position(
                                    center.x + Math.cos(angle) * 1.3,
                                    center.y + 0.6 + Math.sin(angle) * 1.3,
                                    center.z, level);
                            level.addParticle(i == 0 ? new FlameParticle(p) : new ElectricSparkParticle(p));
                        }
                    });
                }
                delayed(26, done);
            }
            case "helix" -> {
                // two critical strands twisting upward
                for (int step = 0; step <= 24; step++) {
                    int s = step;
                    delayed(s, () -> {
                        double angle = Math.toRadians(s * 45.0);
                        for (int strand = 0; strand < 2; strand++) {
                            double a = angle + strand * Math.PI;
                            level.addParticle(new CriticalParticle(new Position(
                                    center.x + Math.cos(a) * 0.9,
                                    center.y + 0.3 + s * 0.12,
                                    center.z + Math.sin(a) * 0.9, level)));
                        }
                    });
                }
                delayed(30, done);
            }
            case "fountain" -> {
                // water droplets arcing up and falling back
                for (int step = 0; step <= 20; step++) {
                    int s = step;
                    delayed(s, () -> {
                        for (int drop = 0; drop < 3; drop++) {
                            double t = ((s * 3 + drop * 7) % 21) / 20.0;
                            double spread = 0.7 * t;
                            double ox = (ThreadLocalRandom.current().nextDouble() - 0.5) * spread;
                            double oz = (ThreadLocalRandom.current().nextDouble() - 0.5) * spread;
                            double y = center.y + 9.6 * t * (1 - t); // parabola, peak ~2.4
                            level.addParticle(new WaterSplashParticle(new Position(
                                    center.x + ox, y, center.z + oz, level)));
                        }
                    });
                }
                delayed(24, done);
            }
            default -> done.run();
        }
    }

    private void delayed(int ticks, Runnable task) {
        getServer().getScheduler().scheduleDelayedTask(this, task, Math.max(0, ticks));
    }

    private void ring(Level level, Position center, int step, boolean flame) {
        ring(level, center, step, flame, false);
    }

    /** Four particles orbiting the case, rising with every step. */
    private void ring(Level level, Position center, int step, boolean flame, boolean magic) {
        double y = center.y + step * 0.18;
        for (int i = 0; i < 4; i++) {
            double angle = Math.toRadians(step * 40 + i * 90);
            Position p = new Position(
                    center.x + Math.cos(angle) * 1.2, y, center.z + Math.sin(angle) * 1.2, level);
            if (magic) {
                level.addParticle(new EnchantmentTableParticle(p));
            } else if (flame) {
                level.addParticle(new FlameParticle(p));
            } else {
                level.addParticle(new ElectricSparkParticle(p));
            }
        }
    }

    private Position above(Position center, double dy) {
        return new Position(center.x, center.y + dy, center.z, center.getLevel());
    }

    // ------------------------------------------------------------- hologram

    /** Resolves the hologram text for a case; {@code null} = disabled. */
    private String hologramText(CaseData data) {
        if (!hologramEnabled) return null;
        String text;
        if (data.hologram != null) {
            if (data.hologram.equalsIgnoreCase("off")) return null;
            text = data.hologram;
        } else {
            text = hologramText;
        }
        if (text == null || text.isEmpty()) return null;
        return text.replace("{case}", caseLabel(data));
    }

    /**
     * Per-viewer floating text: every player in range gets their OWN particle, so
     * the optional «Ключи: N» line shows that player's key count. Particles whose
     * viewer left the range or the server are hidden and dropped next tick.
     */
    private void updateHolograms() {
        Set<String> active = new HashSet<>();
        double maxSq = 32 * 32;
        for (CaseData data : repository.all()) {
            String base = hologramText(data);
            if (base == null) continue;
            Level level = caseLevel(data);
            if (level == null) continue;
            Position pos = new Position(data.x + 0.5, data.y + 1.75, data.z + 0.5, level);
            for (Player viewer : level.getPlayers().values()) {
                double dx = viewer.x - pos.x, dy = viewer.y - pos.y, dz = viewer.z - pos.z;
                if (dx * dx + dy * dy + dz * dz > maxSq) continue;
                String text = base;
                if (keysEnabled) {
                    text = text + "\n§7Ключи: §f" + keys.get(viewer.getName(), data.name);
                }
                String key = data.name + '\u0000' + viewer.getUniqueId();
                active.add(key);
                FloatingTextParticle particle = holograms.get(key);
                if (particle != null
                        && (particle.x != pos.x || particle.y != pos.y || particle.z != pos.z)) {
                    hideParticle(particle);
                    holograms.remove(key);
                    particle = null; // case file moved: rebuild
                }
                if (particle == null) {
                    particle = new FloatingTextParticle(
                            new Location(pos.x, pos.y, pos.z, level), text);
                    holograms.put(key, particle);
                } else if (!text.equals(particle.getTitle())) {
                    particle.setText(text); // ключи изменились — текст обновляется на месте
                }
                level.addParticle(particle, viewer);
            }
        }
        for (String key : new ArrayList<>(holograms.keySet())) {
            if (!active.contains(key)) {
                hideParticle(holograms.remove(key));
            }
        }
    }

    /** Removes this case's floating text for every viewer (delete / hologram off / text change). */
    void hideHologram(String caseName) {
        String prefix = caseName + '\u0000';
        for (String key : new ArrayList<>(holograms.keySet())) {
            if (key.startsWith(prefix)) {
                hideParticle(holograms.remove(key));
            }
        }
    }

    private void hideParticle(FloatingTextParticle particle) {
        if (particle == null) return;
        try {
            particle.setInvisible();
        } catch (Throwable ignored) {
            // Best effort: the text disappears on its own when the chunk reloads.
        }
    }

    private void hideAllHolograms() {
        for (String key : new ArrayList<>(holograms.keySet())) {
            hideParticle(holograms.remove(key));
        }
    }

    // ------------------------------------------------- choice game («4 сундука»)

    private static final class ChoiceGame {
        final CaseData data;
        final Reward reward;
        final String world;
        final Position[] positions;
        final Block[] originals;
        final Player opener;

        ChoiceGame(CaseData data, Reward reward, String world,
                   Position[] positions, Block[] originals, Player opener) {
            this.data = data;
            this.reward = reward;
            this.world = world;
            this.positions = positions;
            this.originals = originals;
            this.opener = opener;
        }
    }

    /**
     * Ставит 4 реальных сундука вокруг кейса (смещения ±2 по X/Z, Y = кейса);
     * игрок выбирает один — выдаётся заранее выбранная награда. false → одна из
     * позиций занята, нет мира или уже идёт другая игра — вызывающий рисует
     * обычную анимацию (fallback).
     */
    private boolean startChoiceGame(Player player, CaseData data, Reward reward) {
        if (choiceGame != null) return false;
        Level level = caseLevel(data);
        if (level == null) return false;
        int[][] offsets = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}};
        Position[] positions = new Position[4];
        Block[] originals = new Block[4];
        for (int i = 0; i < 4; i++) {
            int x = data.x + offsets[i][0], z = data.z + offsets[i][1];
            Position pos = new Position(x + 0.5, data.y, z + 0.5, level);
            Block block = level.getBlock(pos);
            if (!block.isAir()) return false; // место занято — fallback на обычную анимацию
            positions[i] = pos;
            originals[i] = block;
        }
        for (Position pos : positions) {
            // РЕАЛЬНЫЕ блоки: событие клика в PNX приходит только по настоящим блокам
            level.setBlock(pos, Block.get(BlockID.CHEST, level,
                    pos.getFloorX(), pos.getFloorY(), pos.getFloorZ()));
        }
        choiceGame = new ChoiceGame(data, reward, data.world, positions, originals, player);
        player.sendMessage(msg("choice-wait", "case", caseLabel(data)));
        getServer().getScheduler().scheduleDelayedTask(this, () -> {
            ChoiceGame game = choiceGame;
            if (game != null && game.opener.getUniqueId().equals(player.getUniqueId())) {
                resolveChoice(-1); // таймаут: сундуки исчезают, награда без выбора
            }
        }, Math.max(1, choiceTimeoutSeconds) * 20);
        return true;
    }

    /** true = клик обработан (выбор сделан, сундуки исчезли, награда выдана). */
    boolean handleChoiceClick(Player player, String world, int x, int y, int z) {
        ChoiceGame game = choiceGame;
        if (game == null || !game.world.equals(world)
                || !game.opener.getUniqueId().equals(player.getUniqueId())) {
            return false;
        }
        for (int i = 0; i < game.positions.length; i++) {
            Position pos = game.positions[i];
            if (pos.getFloorX() == x && pos.getFloorY() == y && pos.getFloorZ() == z) {
                resolveChoice(i);
                return true;
            }
        }
        return false;
    }

    /** true = блок принадлежит активной мини-игре (ломать его нельзя). */
    boolean isChoiceBlock(String world, int x, int y, int z) {
        ChoiceGame game = choiceGame;
        if (game == null || !game.world.equals(world)) return false;
        for (Position pos : game.positions) {
            if (pos.getFloorX() == x && pos.getFloorY() == y && pos.getFloorZ() == z) return true;
        }
        return false;
    }

    /** chosenIndex -1 = таймаут: сундуки исчезают, награда выдаётся без выбора. */
    private void resolveChoice(int chosenIndex) {
        ChoiceGame game = choiceGame;
        if (game == null) return;
        choiceGame = null;
        restoreBlocks(game);
        Level level = caseLevel(game.data);
        if (level != null) {
            Position center = caseCenter(game.data, level);
            if (sounds && !soundWin.isEmpty()) {
                level.addSound(center, soundWin, 1f, 1.2f);
            }
            if (particles && chosenIndex >= 0) {
                Position chosen = game.positions[chosenIndex];
                level.addParticle(new ExplodeParticle(chosen));
                level.addParticle(new FlameParticle(chosen));
            }
        }
        deliver(game.opener, game.data, game.reward);
    }

    private void restoreBlocks(ChoiceGame game) {
        Level level = caseLevel(game.data);
        if (level == null) return;
        for (int i = 0; i < game.positions.length; i++) {
            try {
                level.setBlock(game.positions[i], game.originals[i]);
            } catch (Throwable ignored) {
            }
        }
    }
}
