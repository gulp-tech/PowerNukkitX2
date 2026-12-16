import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;

/** Bytecode-only compatibility patch for the exact KubixMENU 1.2.5 supplied by the user. */
public final class PatchKubixMenu {
    private static final String TARGET = "ru/kubixmc/kubixmenu/KubixMenuPlugin.class";
    private static final String OWNER = "org/powernukkitx/item/Item";
    private static final Map<String,String> METHODS = Map.of(
        "addEnchantment([Lorg/powernukkitx/item/enchantment/Enchantment;)V",
        "([Lorg/powernukkitx/item/enchantment/Enchantment;)Lorg/powernukkitx/item/Item;",
        "setCount(I)V", "(I)Lorg/powernukkitx/item/Item;");
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("input.jar output.jar");
        Path input = Path.of(args[0]), output = Path.of(args[1]);
        if (input.toAbsolutePath().normalize().equals(output.toAbsolutePath().normalize()))
            throw new IllegalArgumentException("Do not overwrite original JAR");
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(input)));
        if (!hash.equals("fadddcfcd2732ca7b5e6d47a3b5753624cfd3ed22a7f768856b9362199b6ffae")) throw new IllegalArgumentException("Unexpected input JAR SHA-256: " + hash);
        byte[] patched;
        Map<String,Integer> counts = new HashMap<>();
        try (JarFile jar = new JarFile(input.toFile())) {
            var entry = jar.getJarEntry(TARGET);
            if (entry == null) throw new IOException("Missing plugin class");
            byte[] original = jar.getInputStream(entry).readAllBytes();
            ClassReader reader = new ClassReader(original);
            ClassWriter writer = new ClassWriter(reader, 0);
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    MethodVisitor delegate = super.visitMethod(access, name, desc, signature, exceptions);
                    return new MethodVisitor(Opcodes.ASM9, delegate) {
                        @Override public void visitMethodInsn(int opcode, String owner, String method, String descriptor, boolean itf) {
                            String key = method + descriptor;
                            String replacement = OWNER.equals(owner) ? METHODS.get(key) : null;
                            if (replacement != null) {
                                if (opcode != Opcodes.INVOKEVIRTUAL || itf) throw new IllegalStateException("Unexpected invoke " + key);
                                counts.merge(key, 1, Integer::sum);
                                super.visitMethodInsn(opcode, owner, method, replacement, false);
                                super.visitInsn(Opcodes.POP);
                            } else super.visitMethodInsn(opcode, owner, method, descriptor, itf);
                        }
                    };
                }
            }, 0);
            for (String key : METHODS.keySet()) if (counts.getOrDefault(key, 0) != 1)
                throw new IllegalStateException("Expected exactly one call for " + key + ", got " + counts.getOrDefault(key, 0));
            patched = writer.toByteArray();
            Path parent = output.toAbsolutePath().getParent();
            Files.createDirectories(parent);
            try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(output))) {
                Enumeration<JarEntry> entries = jar.entries();
                while (entries.hasMoreElements()) {
                    JarEntry src = entries.nextElement();
                    JarEntry dst = new JarEntry(src.getName());
                    dst.setTime(src.getTime());
                    out.putNextEntry(dst);
                    if (!src.isDirectory()) {
                        if (src.getName().equals(TARGET)) out.write(patched);
                        else try (InputStream in = jar.getInputStream(src)) { in.transferTo(out); }
                    }
                    out.closeEntry();
                }
            }
        }
        System.out.println("Patched " + counts + " -> " + output);
    }
}
