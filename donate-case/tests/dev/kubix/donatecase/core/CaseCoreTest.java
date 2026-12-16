package dev.kubix.donatecase.core;

import org.yaml.snakeyaml.Yaml;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

/** Headless core tests: repository YAML round-trip, weighted picking, history log. */
public final class CaseCoreTest {
    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
    }

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("donatecase-test");

        // --- names ---
        check(CaseData.isValidName("vip_case-1"), "valid name");
        check(!CaseData.isValidName("VIP Case"), "spaces/upper rejected");
        check(!CaseData.isValidName(""), "empty rejected");
        check(!CaseData.isValidName("../../etc"), "path traversal rejected");

        // --- repository round-trip ---
        CaseRepository repo = new CaseRepository(tmp.resolve("cases"));
        CaseRepository.LoadResult first = repo.loadAll();
        check(first.loaded == 0 && first.skipped.isEmpty(), "fresh repo is empty");
        check(Files.isDirectory(tmp.resolve("cases")), "cases dir created by the jar, not shipped");

        CaseData data = new CaseData("vip", "world", 10, 64, -3);
        data.rewards.add(new Reward("minecraft:diamond", 0, 3, "", 10));
        data.rewards.add(new Reward("minecraft:stone", 0, 16, "Обычный камень", 90));
        repo.save(data);
        check(Files.exists(tmp.resolve("cases/vip.yml")), "case file appears on create");

        CaseRepository reloaded = new CaseRepository(tmp.resolve("cases"));
        CaseRepository.LoadResult second = reloaded.loadAll();
        check(second.loaded == 1, "one file loaded");
        CaseData loaded = reloaded.byName("vip");
        check(loaded != null, "case found by name");
        check(loaded.x == 10 && loaded.y == 64 && loaded.z == -3 && "world".equals(loaded.world), "position round-trip");
        check(loaded.rewards.size() == 2, "rewards round-trip");
        check(loaded.rewards.get(0).count == 3 && loaded.rewards.get(0).weight == 10, "reward fields round-trip");
        check("Обычный камень".equals(loaded.rewards.get(1).name), "cyrillic custom name round-trip");
        check(reloaded.byPos("world", 10, 64, -3) != null, "position index");
        check(reloaded.byPos("world", 11, 64, -3) == null, "position index miss");

        // broken file is skipped, not fatal
        Files.writeString(tmp.resolve("cases/broken.yml"), "not: [valid: yaml: {", StandardCharsets.UTF_8);
        CaseRepository third = new CaseRepository(tmp.resolve("cases"));
        CaseRepository.LoadResult thirdResult = third.loadAll();
        check(thirdResult.loaded == 1 && thirdResult.skipped.contains("broken.yml"), "broken file skipped");
        Files.delete(tmp.resolve("cases/broken.yml"));

        // --- v2: command rewards, per-case animation/hologram round-trip ---
        CaseData v2 = new CaseData("vip2", "world", 1, 2, 3);
        v2.rewards.add(Reward.command("lp user %player% parent add vip", 5));
        v2.rewards.add(new Reward("minecraft:apple", 0, 1, "", 95));
        v2.animation = "fireworks";
        v2.hologram = "§bОсобый кейс";
        repo.save(v2);
        CaseRepository reloaded2 = new CaseRepository(tmp.resolve("cases"));
        reloaded2.loadAll();
        CaseData back2 = reloaded2.byName("vip2");
        check(back2 != null, "v2 case loads");
        Reward cmd = back2.rewards.get(0);
        check(cmd.isCommand(), "command reward type round-trips");
        check("lp user %player% parent add vip".equals(cmd.command), "command text round-trips");
        check(cmd.weight == 5, "command weight round-trips");
        check("fireworks".equals(back2.animation), "per-case animation round-trips");
        check("§bОсобый кейс".equals(back2.hologram), "custom hologram text round-trips");
        check(cmd.describe().startsWith("cmd: "), "command describe");
        // hologram tri-state: null means global default and must stay absent
        CaseData globalHolo = new CaseData("plain", "world", 0, 0, 0);
        repo.save(globalHolo);
        CaseRepository reloaded3 = new CaseRepository(tmp.resolve("cases"));
        reloaded3.loadAll();
        check(reloaded3.byName("plain").hologram == null, "absent hologram = global default");
        check(reloaded3.byName("plain").animation == null, "absent animation = global default");
        repo.delete("vip2");
        repo.delete("plain");

        // /donatecase reload: loadAll re-reads hand-edited files from disk
        Files.writeString(tmp.resolve("cases/vip.yml"), """
                name: vip
                world: world
                x: 1
                y: 2
                z: 3
                rewards:
                - type: command
                  command: "lp user %player% parent add vip"
                  weight: 5
                """, StandardCharsets.UTF_8);
        CaseRepository fourth = new CaseRepository(tmp.resolve("cases"));
        fourth.loadAll();
        check(fourth.byName("vip") != null && fourth.byName("vip").rewards.get(0).weight == 5,
                "external file loaded");
        Files.writeString(tmp.resolve("cases/vip.yml"), """
                name: vip
                world: world
                x: 1
                y: 2
                z: 3
                rewards:
                - type: command
                  command: "lp user %player% parent add vip"
                  weight: 42
                """, StandardCharsets.UTF_8);
        fourth.loadAll();
        check(fourth.byName("vip").rewards.get(0).weight == 42, "reload picks up external edits");
        Files.delete(tmp.resolve("cases/vip.yml"));

        check(reloaded.delete("vip"), "delete existing");
        check(!reloaded.delete("vip"), "delete missing");
        check(reloaded.byName("vip") == null && reloaded.size() == 0, "gone after delete");

        // --- YAML shape is plain data (safe to hand-edit) ---
        CaseData shape = new CaseData("shape", "world", 1, 2, 3);
        shape.rewards.add(new Reward("minecraft:apple", 0, 1, "", 1));
        String dumped = new Yaml().dump(CaseRepository.toMap(shape));
        check(dumped.contains("name:") && dumped.contains("rewards:"), "yaml has expected keys");
        CaseData back = CaseRepository.readYaml(new ByteArrayInputStream(dumped.getBytes(StandardCharsets.UTF_8)));
        check(back != null && "shape".equals(back.name), "yaml readable back");

        // --- weighted picker: deterministic with a fixed Random ---
        Reward rare = new Reward("minecraft:diamond", 0, 1, "", 1);
        Reward common = new Reward("minecraft:dirt", 0, 1, "", 999);
        List<Reward> rewards = List.of(rare, common);
        Random zero = new Random() {
            @Override public double nextDouble() { return 0.0; }
        };
        Random almostOne = new Random() {
            @Override public double nextDouble() { return 0.9999999; }
        };
        check(RewardPicker.pick(rewards, zero) == rare, "low roll picks first reward");
        check(RewardPicker.pick(rewards, almostOne) == common, "high roll picks last reward");
        check(RewardPicker.pick(List.of(rare), zero) == rare, "single reward always");
        check(RewardPicker.pick(List.of(), zero) == null, "empty -> null");
        // weight <= 0 counts as 1, never crashes
        Reward brokenWeight = new Reward("minecraft:stick", 0, 1, "", 0);
        check(RewardPicker.pick(List.of(brokenWeight, common), almostOne) == common, "zero weight behaves as 1");

        // --- history log ---
        HistoryLog history = new HistoryLog(tmp.resolve("history.log"));
        for (int i = 1; i <= 5; i++) {
            history.append("line" + i);
        }
        List<String> tail = history.tail(3);
        check(tail.equals(List.of("line3", "line4", "line5")), "tail returns last n in order");
        check(history.tail(99).size() == 5, "tail beyond size returns all");
        history.trim(2);
        check(history.tail(10).equals(List.of("line4", "line5")), "trim keeps last max lines");
        check(Files.exists(tmp.resolve("history.log")), "history file created by the jar");

        // --- display name of a case + display name of a command reward ---
        check(Reward.command("say hi", 1).describe().startsWith("cmd: "),
                "unnamed command keeps cmd: description");
        CaseData named = new CaseData("donate", "world", 11, 79, 51);
        named.display = "донатом";
        Reward lord = Reward.command("lp user %player% parent add vlastelin", 7);
        lord.name = "Властелин";
        named.rewards.add(lord);
        check("Властелин".equals(lord.describe()), "command reward describes as its display name");
        repo.save(named);
        CaseRepository reloadedNamed = new CaseRepository(tmp.resolve("cases"));
        reloadedNamed.loadAll();
        CaseData backNamed = reloadedNamed.byName("donate");
        check(backNamed != null && "донатом".equals(backNamed.display), "case display round-trips");
        check(backNamed.rewards.get(0).isCommand(), "still a command reward after name");
        check("Властелин".equals(backNamed.rewards.get(0).describe()), "command display name round-trips");
        repo.delete("donate");

        // --- virtual keys store ---
        KeysStore keys = new KeysStore(tmp.resolve("keys.yml"));
        keys.add("MUSD38", "donate", 2);
        keys.add("musd38", "vip", 1);
        check(keys.get("MUSD38", "donate") == 2, "keys add/get, player name case-insensitive");
        check(keys.take("MUSD38", "donate", 1), "take within balance");
        check(keys.get("MUSD38", "donate") == 1, "take reduces balance");
        check(!keys.take("MUSD38", "donate", 5), "take beyond balance fails and changes nothing");
        check(keys.get("MUSD38", "donate") == 1, "failed take left balance intact");
        keys.save();
        check(Files.exists(tmp.resolve("keys.yml")), "keys file created");
        KeysStore keysBack = new KeysStore(tmp.resolve("keys.yml"));
        keysBack.load();
        check(keysBack.get("MUSD38", "donate") == 1 && keysBack.get("MUSD38", "vip") == 1,
                "keys persist across reload");
        check(keysBack.get("nobody", "donate") == 0, "missing player has zero keys");
        check(keysBack.all("MUSD38").size() == 2, "all() lists the player's keys");
        keysBack.add("MUSD38", "donate", -1);
        check(keysBack.get("MUSD38", "donate") == 0, "add with negative delta removes");
        check(keysBack.all("MUSD38").size() == 1, "empty balance drops the entry");

        System.out.println("CaseCoreTest passed");
    }
}
