package id.heartlifesteal.menu;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

/** Mengamankan menu Soul Anchor: semua klik/drag dibatalkan, hanya tombol menu yang diproses. */
public final class MenuListener implements Listener {

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof SoulAnchorMenu menu)) return;
        event.setCancelled(true); // termasuk shift-click dari inventori pemain
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int raw = event.getRawSlot();
        if (raw < 0 || raw >= event.getInventory().getSize()) return; // klik di inventori bawah: abaikan
        menu.handleClick(player, raw);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof SoulAnchorMenu) event.setCancelled(true);
    }
}
