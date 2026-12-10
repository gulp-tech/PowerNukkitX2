import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;

/** Adds chest-backed windows and correct block-entity IDs to the compatibility-patched JAR. */
public final class PatchWindows {
    private static final String PKG = "ru/kubixmc/kubixmenu/";
    private static final Map<String,String> REPLACE = Map.of(
            PKG + "DeferredEntityInventory", PKG + "SingleChestMenuInventory",
            "org/powernukkitx/inventory/fake/DoubleFakeBlock", PKG + "SafeDoubleChest");
    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("input.jar classesDir output.jar");
        Path input = Path.of(args[0]), classes = Path.of(args[1]), output = Path.of(args[2]);
        if (input.toAbsolutePath().normalize().equals(output.toAbsolutePath().normalize()))
            throw new IllegalArgumentException("Do not overwrite input");
        Map<String,Integer> counts = new HashMap<>();
        try (JarFile jar = new JarFile(input.toFile());
             JarOutputStream out = new JarOutputStream(Files.newOutputStream(output))) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry src = entries.nextElement();
                JarEntry dst = new JarEntry(src.getName()); dst.setTime(src.getTime());
                out.putNextEntry(dst);
                if (!src.isDirectory()) {
                    byte[] data = jar.getInputStream(src).readAllBytes();
                    if (src.getName().equals(PKG + "KubixMenuPlugin.class") ||
                        src.getName().equals(PKG + "DoubleChestMenuInventory.class")) {
                        ClassReader reader = new ClassReader(data);
                        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
                        String className = src.getName();
                        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                            @Override public MethodVisitor visitMethod(int a, String name, String d, String s, String[] e) {
                                final String enclosingName = name;
                                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(a, name, d, s, e)) {
                                    @Override public void visitCode() {
                                        super.visitCode();
                                        if (className.equals(PKG + "KubixMenuPlugin.class") && name.equals("onEnable") && d.equals("()V")) {
                                            counts.merge("trace install", 1, Integer::sum);
                                            super.visitVarInsn(Opcodes.ALOAD, 0);
                                            super.visitMethodInsn(Opcodes.INVOKESTATIC, PKG + "MenuTrace", "install",
                                                    "(Lorg/powernukkitx/plugin/PluginBase;)V", false);
                                        } else if (className.equals(PKG + "KubixMenuPlugin.class") && name.equals("onPacketReceive")) {
                                            super.visitVarInsn(Opcodes.ALOAD, 1);
                                            super.visitMethodInsn(Opcodes.INVOKESTATIC, PKG + "MenuTrace", "received",
                                                    "(Lorg/powernukkitx/event/server/PacketReceiveEvent;)V", false);
                                        } else if ((className.equals(PKG + "KubixMenuPlugin.class") && name.equals("openMenu")) ||
                                                (className.equals(PKG + "DoubleChestMenuInventory.class") &&
                                                 List.of("onOpen", "onClose", "openAfterFakeChestSpawn").contains(name))) {
                                            super.visitVarInsn(Opcodes.ALOAD, 1);
                                            super.visitLdcInsn(className.endsWith("KubixMenuPlugin.class") ? "open requested" : "double " + name);
                                            super.visitMethodInsn(Opcodes.INVOKESTATIC, PKG + "MenuTrace", "window",
                                                    "(Lorg/powernukkitx/Player;Ljava/lang/String;)V", false);
                                        }
                                    }
                                    @Override public void visitLdcInsn(Object value) {
                                        if (className.equals(PKG + "KubixMenuPlugin.class") &&
                                                name.equals("effectiveMenuContainerMode") && value.equals("entity")) {
                                            counts.merge("mode label", 1, Integer::sum);
                                            value = "client-side chest";
                                        }
                                        super.visitLdcInsn(value);
                                    }
                                    @Override public void visitTypeInsn(int op, String type) {
                                        String to = op == Opcodes.NEW ? REPLACE.get(type) : null;
                                        if (to != null) { counts.merge("new " + type, 1, Integer::sum); type = to; }
                                        super.visitTypeInsn(op, type);
                                    }
                                    @Override public void visitMethodInsn(int op, String owner, String name, String desc, boolean itf) {
                                        if (className.equals(PKG + "DoubleChestMenuInventory.class")
                                                && enclosingName.equals("openAfterFakeChestSpawn")
                                                && op == Opcodes.INVOKEVIRTUAL && owner.equals("org/powernukkitx/Player")
                                                && name.equals("sendPacket") && desc.equals("(Lorg/cloudburstmc/protocol/bedrock/packet/BedrockPacket;)V")) {
                                            counts.merge("double dispatch", 1, Integer::sum);
                                            super.visitVarInsn(Opcodes.ALOAD, 0);
                                            super.visitVarInsn(Opcodes.ALOAD, 0);
                                            super.visitFieldInsn(Opcodes.GETFIELD, PKG + "DoubleChestMenuInventory", "plugin", "Lorg/powernukkitx/plugin/PluginBase;");
                                            super.visitMethodInsn(Opcodes.INVOKESTATIC, PKG + "MenuOpenDispatcher", "start",
                                                    "(Lorg/powernukkitx/Player;Lorg/cloudburstmc/protocol/bedrock/packet/BedrockPacket;Lorg/powernukkitx/inventory/fake/FakeInventory;Lorg/powernukkitx/plugin/PluginBase;)V", false);
                                            return;
                                        }
                                        if (className.equals(PKG + "KubixMenuPlugin.class") && enclosingName.equals("openMenu")
                                                && owner.equals("org/powernukkitx/inventory/fake/FakeInventory")
                                                && name.equals("setItemHandler") && desc.equals("(ILorg/powernukkitx/inventory/fake/ItemHandler;)V")) {
                                            counts.merge("guard item handler", 1, Integer::sum);
                                            super.visitMethodInsn(Opcodes.INVOKESTATIC, PKG + "MenuOpenDispatcher", "guard",
                                                    "(Lorg/powernukkitx/inventory/fake/ItemHandler;)Lorg/powernukkitx/inventory/fake/ItemHandler;", false);
                                        }
                                        String to = op == Opcodes.INVOKESPECIAL && name.equals("<init>") ? REPLACE.get(owner) : null;
                                        if (to != null) { counts.merge("init " + owner, 1, Integer::sum); owner = to; }
                                        super.visitMethodInsn(op, owner, name, desc, itf);
                                    }
                                };
                            }
                        }, 0);
                        data = writer.toByteArray();
                    }
                    out.write(data);
                }
                out.closeEntry();
            }
            for (String old : REPLACE.keySet()) for (String prefix : List.of("new ", "init "))
                if (counts.getOrDefault(prefix + old, 0) != 1)
                    throw new IllegalStateException("Unexpected count: " + prefix + old + " = " + counts.getOrDefault(prefix + old, 0));
            if (counts.getOrDefault("mode label", 0) != 1) throw new IllegalStateException("Unexpected mode label count");
            if (counts.getOrDefault("trace install", 0) != 1) throw new IllegalStateException("Unexpected trace install count");
            if (counts.getOrDefault("guard item handler", 0) != 1) throw new IllegalStateException("Unexpected guarded handler count");
            if (counts.getOrDefault("double dispatch", 0) != 1) throw new IllegalStateException("Unexpected double dispatch count");
            for (String name : List.of("SingleChestMenuInventory", "SafeSingleChest", "SafeDoubleChest", "MenuTrace", "MenuPacketTrace", "MenuOpenDispatcher", "MenuOpenDispatcher$State", "FakeChestOwnership", "FakeChestOwnership$Owner")) {
                String path = PKG + name + ".class";
                if (jar.getEntry(path) != null) throw new IllegalStateException("Entry exists: " + path);
                JarEntry dst = new JarEntry(path); dst.setTime(0L);
                out.putNextEntry(dst); out.write(Files.readAllBytes(classes.resolve(path))); out.closeEntry();
            }
        } catch (Exception e) { Files.deleteIfExists(output); throw e; }
        System.out.println("Patched windows " + counts + " -> " + output);
    }
}
