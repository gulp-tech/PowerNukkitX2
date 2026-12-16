package dev.kubix.regionguard.core;
import java.util.*;
public final class RegionPolicyTest {
 public static void main(String[] args) {
  var manager = new ChunkRegionManager(); var policy = new RegionPolicy(manager);
  UUID owner = UUID.randomUUID(), stranger = UUID.randomUUID();
  Region p = new Region("w","parent",-5,-5,-5,5,5,5,0,null,Set.of(owner),Set.of(),Map.of());
  Region c = new Region("w","child",-1,-1,-1,1,1,1,2,"parent",Set.of(),Set.of(),Map.of());
  manager.put(p); manager.put(c);
  if (!policy.canBuild(owner,"w",0,0,0,"block-break")) throw new AssertionError("inherited member");
  if (policy.canBuild(stranger,"w",0,0,0,"block-break")) throw new AssertionError("stranger");
  if (!policy.canBuild(stranger,"w",20,0,0,"block-break")) throw new AssertionError("outside");
  manager.put(c.copy(-1,-1,-1,1,1,1,2,"parent",Set.of(),Set.of(),Map.of("block-break",FlagValue.ALLOW),Map.of()));
  if (!policy.canBuild(stranger,"w",0,0,0,"block-break")) throw new AssertionError("explicit allow");
  if (policy.canBuild(stranger,"w",0,0,0,"block-place")) throw new AssertionError("separate flag");
  manager.put(c.copy(-1,-1,-1,1,1,1,2,"parent",Set.of(),Set.of(),Map.of("build",FlagValue.DENY),Map.of()));
  if (policy.canBuild(owner,"w",0,0,0,"block-place")) throw new AssertionError("explicit deny");
  manager.put(c.copy(-1,-1,-1,1,1,1,2,"parent",Set.of(),Set.of(),Map.of("interact",FlagValue.DENY,"use",FlagValue.ALLOW,"chest-access",FlagValue.DENY),Map.of()));
  if (!policy.canInteract(stranger,"w",0,0,0,"use")) throw new AssertionError("use overrides interact");
  if (policy.canInteract(owner,"w",0,0,0,"chest-access")) throw new AssertionError("chest deny overrides interact and membership");
  if (policy.canInteract(owner,"w",0,0,0,"other")) throw new AssertionError("interact fallback");
  System.out.println("RegionPolicy tests passed");
 }
}
