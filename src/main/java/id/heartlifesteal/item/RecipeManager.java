package id.heartlifesteal.item;

import id.heartlifesteal.HeartLifestealPlugin;
import id.heartlifesteal.config.Settings;
import id.heartlifesteal.config.Settings.RecipeSettings;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;

import java.util.Map;

/** Mendaftarkan resep crafting Relic of Life (recipe.yml) dan Soul Anchor (recipe-soul-anchor.yml). */
public final class RecipeManager {

    private final HeartLifestealPlugin plugin;
    private final NamespacedKey relicKey;
    private final NamespacedKey anchorKey;

    public RecipeManager(HeartLifestealPlugin plugin) {
        this.plugin = plugin;
        this.relicKey = new NamespacedKey(plugin, "relic_of_life");
        this.anchorKey = new NamespacedKey(plugin, "soul_anchor");
    }

    public NamespacedKey relicKey() { return relicKey; }
    public NamespacedKey anchorKey() { return anchorKey; }

    /** Daftarkan ulang semua resep sesuai pengaturan saat ini (aman dipanggil berulang). */
    public void register() {
        unregister();
        Settings s = plugin.settings();
        registerOne(relicKey, ItemFactory.Kind.RELIC, s.recipe, s.relic.enabled());
        registerOne(anchorKey, ItemFactory.Kind.ANCHOR, s.anchorRecipe, s.anchor.enabled());
    }

    private void registerOne(NamespacedKey key, ItemFactory.Kind kind, RecipeSettings r, boolean itemEnabled) {
        if (!r.enabled() || !itemEnabled) return;
        ItemStack result = plugin.items().create(kind, r.resultAmount());
        ShapedRecipe recipe = new ShapedRecipe(key, result);
        recipe.shape(r.shape().toArray(new String[0]));
        for (Map.Entry<Character, Material> e : r.ingredients().entrySet()) {
            recipe.setIngredient(e.getKey(), e.getValue());
        }
        try {
            Bukkit.addRecipe(recipe);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Gagal mendaftarkan resep " + key.toString() + ": " + ex.getMessage());
            return;
        }
        if (r.autoDiscover()) {
            for (Player p : Bukkit.getOnlinePlayers()) p.discoverRecipe(key);
        }
    }

    public void unregister() {
        Bukkit.removeRecipe(relicKey);
        Bukkit.removeRecipe(anchorKey);
    }

    public void discover(Player player) {
        Settings s = plugin.settings();
        if (s.recipe.enabled() && s.recipe.autoDiscover() && s.relic.enabled()) player.discoverRecipe(relicKey);
        if (s.anchorRecipe.enabled() && s.anchorRecipe.autoDiscover() && s.anchor.enabled()) player.discoverRecipe(anchorKey);
    }
}
