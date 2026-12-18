package id.heartlifesteal.listener;

import id.heartlifesteal.HeartLifestealPlugin;
import id.heartlifesteal.config.Settings;
import id.heartlifesteal.data.PlayerData;
import id.heartlifesteal.item.ItemFactory;
import id.heartlifesteal.service.HeartService;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.net.InetAddress;

/** Lifesteal: korban kehilangan heart, pembunuh yang valid mendapat Blood (dengan anti-farming). */
public final class DeathListener implements Listener {

    private final HeartLifestealPlugin plugin;

    public DeathListener(HeartLifestealPlugin plugin) {
        this.plugin = plugin;
    }

    private static boolean isNpc(Player p) {
        return p.hasMetadata("NPC"); // Citizens dan sejenisnya
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Settings s = plugin.settings();
        if (!s.lifestealEnabled) return;

        Player victim = event.getEntity();
        if (isNpc(victim)) return;

        Player killer = victim.getKiller();
        boolean pvp = killer != null
                && !killer.getUniqueId().equals(victim.getUniqueId())
                && !isNpc(killer);
        if (!pvp && !s.loseHeartOnNonPvp) return;

        HeartService hearts = plugin.hearts();
        PlayerData data = hearts.profile(victim);
        if (data.eliminated()) return; // sudah tereliminasi: cegah pengurangan ganda

        int before = data.hearts();
        String cause = pvp ? "PVP" : causeOf(victim);
        HeartService.Change change = hearts.setHearts(data, before - s.heartsLostPerDeath, cause, pvp ? killer : null);

        if (!change.eliminatedNow() && change.after() < before) {
            plugin.messages().send(victim, "heart-decreased", "amount", before - change.after(),
                    "hearts", change.after(), "max", s.limits.maxHearts());
        }

        int lost = before - change.after();
        if (pvp) {
            awardBlood(killer, victim);
        } else if (s.nonPvpDropEnabled && s.blood.enabled() && lost > 0) {
            dropBlood(victim, lost * s.nonPvpBloodPerHeart);
        }
    }

    /** Kematian tanpa pembunuh (lingkungan, mob, bunuh diri, dll.): heart yang hilang jatuh sebagai Blood. */
    private void dropBlood(Player victim, int amount) {
        Settings s = plugin.settings();
        World world = victim.getWorld();
        Location at = victim.getLocation();
        if (at.getY() < world.getMinHeight()) at = world.getSpawnLocation(); // mati di void: jatuh di spawn dunia
        int remaining = amount;
        while (remaining > 0) {
            int n = Math.min(remaining, 64);
            ItemStack stack = plugin.items().create(ItemFactory.Kind.BLOOD, n);
            Item dropped = world.dropItemNaturally(at, stack);
            if (s.nonPvpDropInvulnerable) dropped.setInvulnerable(true); // tidak hangus di lava/api/ledakan
            remaining -= n;
        }
        plugin.messages().send(victim, "heart-dropped", "amount", amount,
                "x", at.getBlockX(), "y", at.getBlockY(), "z", at.getBlockZ());
    }

    private static String causeOf(Player victim) {
        EntityDamageEvent last = victim.getLastDamageCause();
        return last == null ? "UNKNOWN" : last.getCause().name();
    }

    private void awardBlood(Player killer, Player victim) {
        Settings s = plugin.settings();
        if (!s.blood.enabled() || s.bloodPerKill <= 0) return;

        long now = System.currentTimeMillis();
        if (s.antiFarmEnabled) {
            if (s.antiFarmSameIp && sameIp(killer, victim)) {
                plugin.messages().send(killer, "blood-blocked-ip");
                return;
            }
            long remaining = plugin.antiFarm().remainingSeconds(
                    killer.getUniqueId(), victim.getUniqueId(), now, s.antiFarmCooldown);
            if (remaining > 0) {
                plugin.messages().send(killer, "blood-cooldown", "victim", victim.getName(), "seconds", remaining);
                return;
            }
            plugin.antiFarm().record(killer.getUniqueId(), victim.getUniqueId(), now);
            plugin.data().saveCooldown(killer.getUniqueId(), victim.getUniqueId(), now);
        }

        plugin.items().give(killer, ItemFactory.Kind.BLOOD, s.bloodPerKill);
        PlayerData killerData = plugin.hearts().profile(killer);
        killerData.setLastBloodAt(now);
        plugin.data().save(killerData);
        plugin.messages().send(killer, "blood-received", "amount", s.bloodPerKill);
    }

    private static boolean sameIp(Player a, Player b) {
        if (a.getAddress() == null || b.getAddress() == null) return false;
        InetAddress ia = a.getAddress().getAddress();
        InetAddress ib = b.getAddress().getAddress();
        return ia != null && ia.equals(ib);
    }
}
