package dev.kubix.regionguard.storage;
import dev.kubix.regionguard.core.*;
import java.nio.file.*;
import java.util.*;

public final class RegionFileTest {
 public static void main(String[] args) throws Exception {
  Path dir = Files.createTempDirectory("region-file-test");
  try {
   Path path = dir.resolve("regions.json"); RegionFile file = new RegionFile(path);
   if (!file.load().isEmpty()) throw new AssertionError();
   var uuid = UUID.randomUUID();
   Region parent = new Region("world", "p", -50,-1,-50, 50,200,50, 0, null, Set.of(uuid), Set.of(), Map.of("build",FlagValue.DENY), Map.of("greeting","Hello"));
   Region child = new Region("world", "c", -1,-1,-1,1,1,1, 10, "p", Set.of(), Set.of(uuid), Map.of(),Map.of());
   file.save(List.of(child, parent)); var loaded = file.load();
   if (!loaded.equals(List.of(parent,child))) throw new AssertionError("roundtrip or parent order: " + loaded);
   var manager = new ChunkRegionManager(); loaded.forEach(manager::put);
   if (manager.resolveFlag("world",0,0,0,"build").orElseThrow() != FlagValue.DENY) throw new AssertionError();
   Files.writeString(path, "{\"version\":1,\"regions\":[");
   try { file.load(); throw new AssertionError("corruption silently accepted"); } catch (java.io.IOException expected) { }
   file.save(List.of(child));
   try { file.load(); throw new AssertionError("missing parent accepted"); } catch (java.io.IOException expected) { }
   file.save(List.of(parent, parent));
   try { file.load(); throw new AssertionError("duplicate accepted"); } catch (java.io.IOException expected) { }
   var cyclic = parent.copy(-50,-1,-50,50,200,50,0,"c",Set.of(uuid),Set.of(),Map.of(),Map.of());
   file.save(List.of(cyclic, child));
   try { file.load(); throw new AssertionError("cycle accepted"); } catch (java.io.IOException expected) { }
   file.save(List.of(parent));
   if (!file.load().equals(List.of(parent))) throw new AssertionError("overwrite");
   var claim = new BlockClaim("world", "block_claim", 4, 70, -8, 12, uuid, "diamond", 1, 0, 123456789L);
   file.save(List.of(parent, claim.toRegion(-64, 319)));
   Region loadedClaim = file.load().stream().filter(r -> r.id().equals("block_claim")).findFirst().orElseThrow();
   if (!BlockClaim.fromRegion(loadedClaim).equals(claim)) throw new AssertionError("claim data did not survive save/restart");
   var writer = new OrderedRegionWriter(file);
   var older = writer.capture(List.of(parent));
   var newer = writer.capture(List.of(parent, child));
   if (!writer.write(newer) || writer.write(older)) throw new AssertionError("stale write must be skipped");
   if (!file.load().equals(List.of(parent, child))) throw new AssertionError("stale write changed disk");
   Path blocked = dir.resolve("not-a-directory"); Files.writeString(blocked, "file");
   var failing = new OrderedRegionWriter(new RegionFile(blocked.resolve("regions.json")));
   var stale = failing.capture(List.of(parent)); var latest = failing.capture(List.of(parent, child));
   try { failing.write(latest); throw new AssertionError("expected I/O error"); } catch (java.io.IOException expected) { }
   if (failing.write(stale)) throw new AssertionError("older write after failed newer write");
   System.out.println("RegionFile tests passed");
  } finally { try(var list = Files.list(dir)) { for(Path p : list.toList()) Files.delete(p); } Files.delete(dir); }
 }
}
