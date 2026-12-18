package id.heartlifesteal.menu;

import id.heartlifesteal.HeartLifestealPlugin;
import id.heartlifesteal.config.Settings;
import id.heartlifesteal.data.PlayerData;
import id.heartlifesteal.item.ItemFactory;
import id.heartlifesteal.util.Effects;
import id.heartlifesteal.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** Menu Soul Anchor: daftar pemain tereliminasi (kepala pemain). Klik kepala = revive (memakai 1 Soul Anchor). */
public final class SoulAnchorMenu implements InventoryHolder {

    private static final int PAGE_SIZE = 45;
    private static final int SLOT_PREV = 45;
    private static final int SLOT_CLOSE = 49;
    private static final int SLOT_NEXT = 53;
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());

    private final HeartLifestealPlugin plugin;
    private final List<PlayerData> targets;
    private int page;
    private Inventory inventory;

    private SoulAnchorMenu(HeartLifestealPlugin plugin, List<PlayerData> targets) {
        this.plugin = plugin;
        this.targets = targets;
    }

    /** Buka menu untuk pemain. Bila tidak ada pemain tereliminasi, hanya mengirim pesan. */
    public static void open(HeartLifestealPlugin plugin, Player player) {
        List<PlayerData> list = plugin.data().all().stream()
                .filter(PlayerData::eliminated)
                .sorted(Comparator.comparingLong(PlayerData::eliminatedAt).reversed()
                        .thenComparing(PlayerData::name, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
        if (list.isEmpty()) {
            plugin.messages().send(player, "soul-anchor-empty");
            return;
        }
        SoulAnchorMenu menu = new SoulAnchorMenu(plugin, list);
        player.openInventory(menu.build());
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    private int pages() {
        return Math.max(1, (targets.size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    private Inventory build() {
        Component title = plugin.messages().component("soul-anchor-title", "page", page + 1, "pages", pages());
        Inventory inv = Bukkit.createInventory(this, 54, title);

        int from = page * PAGE_SIZE;
        int to = Math.min(targets.size(), from + PAGE_SIZE);
        for (int i = from; i < to; i++) inv.setItem(i - from, head(targets.get(i)));

        ItemStack filler = named(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int slot = PAGE_SIZE; slot < 54; slot++) inv.setItem(slot, filler);
        if (page > 0) inv.setItem(SLOT_PREV, named(Material.ARROW, plugin.messages().raw("soul-anchor-prev")));
        inv.setItem(SLOT_CLOSE, named(Material.BARRIER, plugin.messages().raw("soul-anchor-close")));
        if (page < pages() - 1) inv.setItem(SLOT_NEXT, named(Material.ARROW, plugin.messages().raw("soul-anchor-next")));

        this.inventory = inv;
        return inv;
    }

    private ItemStack named(Material material, String name) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.noItalic(name));
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack head(PlayerData d) {
        ItemStack stack = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        if (meta instanceof SkullMeta skull) skull.setOwningPlayer(Bukkit.getOfflinePlayer(d.uuid()));
        meta.displayName(Text.noItalic(plugin.messages().raw("soul-anchor-head-name", "player", d.name())));
        String date = d.eliminatedAt() > 0 ? DATE.format(Instant.ofEpochMilli(d.eliminatedAt())) : "-";
        List<Component> lore = new ArrayList<>();
        for (String line : plugin.messages().list("soul-anchor-head-lore")) {
            lore.add(Text.noItalic(Text.apply(line, "player", d.name(), "date", date,
                    "hearts", plugin.settings().anchorHeartsOnRevive)));
        }
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    // ------------------------------------------------------------------- klik

    /** Dipanggil MenuListener; slot = raw slot pada inventori menu. */
    public void handleClick(Player player, int slot) {
        if (slot == SLOT_CLOSE) {
            closeNextTick(player);
            return;
        }
        if (slot == SLOT_PREV && page > 0) {
            page--;
            reopenNextTick(player);
            return;
        }
        if (slot == SLOT_NEXT && page < pages() - 1) {
            page++;
            reopenNextTick(player);
            return;
        }
        if (slot < 0 || slot >= PAGE_SIZE) return;
        int index = page * PAGE_SIZE + slot;
        if (index >= targets.size()) return;
        revive(player, targets.get(index));
    }

    private void revive(Player player, PlayerData chosen) {
        Settings s = plugin.settings();
        if (!s.anchor.enabled()) {
            plugin.messages().send(player, "item-disabled");
            closeNextTick(player);
            return;
        }
        if (!player.hasPermission("heartlifesteal.soulanchor")) {
            plugin.messages().send(player, "no-permission");
            closeNextTick(player);
            return;
        }
        // data terbaru: bisa saja pemain sudah di-revive orang lain saat menu terbuka
        PlayerData d = plugin.data().find(chosen.uuid());
        if (d == null || !d.eliminated()) {
            plugin.messages().send(player, "soul-anchor-not-eliminated", "player", chosen.name());
            closeNextTick(player);
            return;
        }
        if (!consumeAnchor(player)) {
            plugin.messages().send(player, "soul-anchor-missing");
            closeNextTick(player);
            return;
        }
        plugin.hearts().revive(d, s.anchorHeartsOnRevive);
        Effects.playUse(plugin, player, s.anchor);
        plugin.messages().send(player, "soul-anchor-revived", "player", d.name(), "hearts", d.hearts());
        String broadcast = plugin.messages().raw("soul-anchor-broadcast", "player", d.name(), "reviver", player.getName());
        if (!broadcast.isEmpty()) {
            Bukkit.broadcast(Text.color(plugin.messages().raw("prefix") + broadcast));
        }
        closeNextTick(player);
    }

    /** Ambil 1 Soul Anchor dari inventori (slot yang sedang dipegang diprioritaskan). */
    private boolean consumeAnchor(Player player) {
        PlayerInventory inv = player.getInventory();
        if (takeOne(inv, inv.getHeldItemSlot())) return true;
        int size = inv.getContents().length;
        for (int i = 0; i < size; i++) {
            if (takeOne(inv, i)) return true;
        }
        return false;
    }

    private boolean takeOne(PlayerInventory inv, int index) {
        ItemStack current = inv.getItem(index);
        if (current == null || plugin.items().kindOf(current) != ItemFactory.Kind.ANCHOR) return false;
        if (current.getAmount() <= 1) {
            inv.setItem(index, null);
        } else {
            ItemStack rest = current.clone();
            rest.setAmount(current.getAmount() - 1);
            inv.setItem(index, rest);
        }
        return true;
    }

    private void closeNextTick(Player player) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.closeInventory();
        });
    }

    private void reopenNextTick(Player player) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.openInventory(build());
        });
    }
}
