package dev.kubix.donatecase;

import dev.kubix.donatecase.core.CaseData;
import dev.kubix.donatecase.core.CaseRepository;
import dev.kubix.donatecase.core.HistoryLog;
import dev.kubix.donatecase.core.Reward;
import dev.kubix.donatecase.core.RewardPicker;
import org.powernukkitx.Player;
import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Position;
import org.powernukkitx.level.particle.HappyVillagerParticle;
import org.powernukkitx.level.particle.HeartParticle;
import org.powernukkitx.plugin.PluginBase;
import org.powernukkitx.utils.Config;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Donate cases bound to blocks: {@code /donatecase create} while looking at a
 * block, rewards added in game, right-click opens. Data lives in
 * {@code plugins/DonateCase/}: config.yml, history.log and cases/*.yml —
 * the cases folder only ever contains cases created in game.
 */
public final class DonateCasePlugin extends PluginBase {
    private CaseRepository repository;
    private HistoryLog history;
    private DonateCaseCommand command;

    private int cooldownSeconds;
    private boolean particles;
    private String soundOpen;
    private String soundWin;
    private int historyLimit;

    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();

    private String msgTemplate(String key) {
        Config config = getConfig();
        return config.getString("messages." + key, "§c[DonateCase] missing message: " + key);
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
            loadSettings();
            history.trim(historyLimit);
            command = new DonateCaseCommand(this);
            EventBridge.register(this, new CaseListener(this));
            getLogger().info("DonateCase ready: " + loaded.loaded + " case(s) in "
                    + repository.directory() + ".");
        } catch (Exception | LinkageError error) {
            getLogger().critical("DonateCase startup failed", error);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    /** Reads tuning keys from config.yml; called at enable and on {@code /donatecase reload}. */
    void loadSettings() {
        Config config = getConfig();
        cooldownSeconds = Math.max(0, config.getInt("cooldown-seconds", 3));
        particles = config.getBoolean("particles", true);
        soundOpen = config.getString("sound-open", "random.pop");
        soundWin = config.getString("sound-win", "random.levelup");
        historyLimit = Math.max(10, config.getInt("history-limit", 2000));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (this.command == null) {
            sender.sendMessage("§c[DonateCase] ещё не инициализирован.");
            return true;
        }
        return this.command.execute(sender, args);
    }

    /** Opens a case for a player: cooldown → roll → give → history → effects. */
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
        cooldowns.put(player.getUniqueId(), now);

        Reward reward = RewardPicker.pick(data.rewards, ThreadLocalRandom.current());
        if (reward == null) {
            player.sendMessage(msg("empty-case"));
            return;
        }
        Item item = Item.get(reward.id, reward.meta, Math.max(1, reward.count));
        if (reward.name != null && !reward.name.isEmpty()) item.setCustomName(reward.name);
        Item[] leftover = player.getInventory().addItem(item);
        if (leftover.length > 0 && leftover[0] != null) {
            player.getLevel().dropItem(player, leftover[0]);
        }

        String rewardText = reward.describe();
        try {
            history.append(Instant.now() + " | " + player.getName() + " | " + data.name + " | " + rewardText);
        } catch (IOException error) {
            getLogger().warning("History append failed: " + error.getMessage());
        }

        Position center = new Position(data.x + 0.5, data.y + 1.0, data.z + 0.5, player.getLevel());
        if (soundOpen != null && !soundOpen.isEmpty()) {
            player.getLevel().addSound(center, soundOpen, 1f, 1f);
        }
        if (particles) {
            player.getLevel().addParticle(new HappyVillagerParticle(center));
            player.getLevel().addParticle(new HeartParticle(center));
        }
        if (soundWin != null && !soundWin.isEmpty()) {
            player.getLevel().addSound(center, soundWin, 1f, 1.2f);
        }
        player.sendMessage(msg("opened",
                "player", player.getName(),
                "case", data.name,
                "reward", rewardText));
    }
}
