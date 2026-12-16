import org.powernukkitx.plugin.PluginBase;
import java.util.UUID;
public class PointsProbe extends PluginBase {
 private long balance=10000;
 public long getBalance(UUID id) { getLogger().info("TEST_BALANCE " + balance); return balance; }
 public boolean charge(UUID id, long amount) { if (balance<amount) return false; balance-=amount; getLogger().info("TEST_CHARGE " + amount + " BALANCE " + balance); return true; }
 public void refund(UUID id,long amount) { balance+=amount; getLogger().info("TEST_REFUND " + amount + " BALANCE " + balance); }
 @Override public void onEnable() {
  getServer().getScheduler().scheduleDelayedTask(this,()->{
   try { var target=getServer().getPluginManager().getPlugin("KubixMENU"); Class<?> cls=target.getClass();
    for(String[] field:new String[][]{{"pointsApi",""},{"pointsBalanceMethod","getBalance"},{"pointsChargeMethod","charge"},{"pointsRefundMethod","refund"}}){
     var f=cls.getDeclaredField(field[0]); f.setAccessible(true);
     f.set(target,field[1].isEmpty()?this:field[1].equals("getBalance")?getClass().getMethod(field[1],UUID.class):getClass().getMethod(field[1],UUID.class,long.class));
    } getLogger().info("TEST_POINTS_INJECTED, only temporary in-memory balance, not KubixPoints");
   }catch(Exception e){getLogger().critical("TEST_POINTS_INJECTION_FAILED",e);}
  },20);
 }
}
