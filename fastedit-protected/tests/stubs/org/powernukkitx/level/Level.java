package org.powernukkitx.level;
/** Test-only stand-in, never package this with the plugin. */
public final class Level {
    private final String folderName;
    public Level() { this("test"); }
    public Level(String folderName) { this.folderName = folderName; }
    public String getFolderName() { return folderName; }
}
