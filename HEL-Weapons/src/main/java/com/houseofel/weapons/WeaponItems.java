package com.houseofel.weapons;

import com.houseofel.weapons.engine.WeaponDefinition;
import com.houseofel.weapons.engine.WeaponForm;
import com.houseofel.weapons.engine.WeaponRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.Optional;

/**
 * Real weapon items. A weapon is recognised ONLY by its PersistentDataContainer keys (namespace hel_weapons), never by
 * its name, lore or model: hel_weapons:weapon_id and hel_weapons:form.
 */
public final class WeaponItems {
    public static final String NAMESPACE = "hel_weapons";
    public static final NamespacedKey WEAPON_ID = new NamespacedKey(NAMESPACE, "weapon_id");
    public static final NamespacedKey FORM = new NamespacedKey(NAMESPACE, "form");

    /** A held weapon: its definition, current form and the stack itself. */
    public record Held(WeaponDefinition weapon, WeaponForm form, ItemStack stack) {
        public boolean isForm(String id) {
            return form.id().equals(id);
        }
    }

    private final WeaponRegistry registry;
    /** Per-weapon extra item setup (e.g. Narashi's staff is a hold-to-use item), applied on create and refresh. */
    private final java.util.Map<String, java.util.function.Consumer<ItemStack>> extras = new java.util.HashMap<>();

    /** Looks in use: a form's own item model -> the one shown instead (miriyoku's voxel scythe, 2026-12-16). */
    static final java.util.Map<String, String> LOOKS = new java.util.concurrent.ConcurrentHashMap<>();

    static String look(String itemModel) {
        return LOOKS.getOrDefault(itemModel, itemModel);
    }

    /** Weapon items showing another look than the one in use now get it. @return how many changed. */
    public int refreshLooks(org.bukkit.inventory.Inventory inv) {
        int n = 0;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            Optional<Held> h = read(it);
            if (h.isEmpty() || look(h.get().form().itemModel()).equals(String.valueOf(it.getItemMeta().getItemModel()))) continue;
            setForm(it, h.get().form());
            inv.setItem(i, it);
            n++;
        }
        return n;
    }

    public WeaponItems(WeaponRegistry registry) {
        this.registry = registry;
    }

    public ItemStack create(WeaponDefinition weapon, WeaponForm form) {
        Material base = Material.matchMaterial(weapon.baseItem());
        ItemStack stack = new ItemStack(base == null ? Material.NETHERITE_HOE : base);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text(weapon.displayName(), TextColor.color(0xC9A0DC))
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(tagline(weapon)));
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(WEAPON_ID, PersistentDataType.STRING, weapon.id());
        applyForm(meta, form);
        stack.setItemMeta(meta);
        extras.getOrDefault(weapon.id(), s -> { }).accept(stack);
        return stack;
    }

    private static Component tagline(WeaponDefinition weapon) {
        return Component.text(weapon.tagline(), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, true);
    }

    /**
     * Items of this weapon that still say {@code old} say today's tagline instead. Only that one line of the lore changes,
     * everything else on the item stays. @return how many changed.
     */
    public int replaceTagline(org.bukkit.inventory.Inventory inv, String weaponId, String old) {
        int n = 0;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            Optional<Held> h = read(it).filter(x -> x.weapon().id().equals(weaponId) && !x.weapon().tagline().equals(old));
            if (h.isEmpty() || !it.getItemMeta().hasLore()) continue;
            ItemMeta meta = it.getItemMeta();
            List<Component> lore = new java.util.ArrayList<>(meta.lore());
            boolean changed = false;
            for (int k = 0; k < lore.size(); k++) {
                if (!net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(lore.get(k)).equals(old)) continue;
                lore.set(k, tagline(h.get().weapon()));
                changed = true;
            }
            if (!changed) continue;
            meta.lore(lore);
            it.setItemMeta(meta);
            inv.setItem(i, it);
            n++;
        }
        return n;
    }

    /**
     * Weapon items made on an older base item (2026-12-13: the leek and anchor moved off STICK, Litematica's tool) are
     * rebuilt on the current one, same weapon and form. @return how many were replaced.
     */
    public int migrateBase(org.bukkit.inventory.Inventory inv) {
        int n = 0;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            Optional<Held> h = read(it);
            if (h.isEmpty()) continue;
            Material want = Material.matchMaterial(h.get().weapon().baseItem());
            if (want == null || it.getType() == want) continue;
            inv.setItem(i, create(h.get().weapon(), h.get().form()));
            n++;
        }
        return n;
    }

    public void customize(String weaponId, java.util.function.Consumer<ItemStack> extra) {
        extras.put(weaponId, extra);
    }

    /** Brings an older copy of a weapon item up to date in place (its form's model + the weapon's extra setup). */
    public void refresh(Held held) {
        setForm(held.stack(), held.form());
        extras.getOrDefault(held.weapon().id(), s -> { }).accept(held.stack());
    }

    private static void applyForm(ItemMeta meta, WeaponForm form) {
        meta.getPersistentDataContainer().set(FORM, PersistentDataType.STRING, form.id());
        meta.setItemModel(NamespacedKey.fromString(look(form.itemModel())));
    }

    /** Only what the form can do; what it looks like stays until {@link #refreshLook} (miriyoku's transformation film). */
    public void setRules(ItemStack stack, WeaponForm form) {
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(FORM, PersistentDataType.STRING, form.id());
        stack.setItemMeta(meta);
    }

    /** A weapon that does not look like its form does now. @return whether it changed. */
    public boolean refreshLook(ItemStack stack) {
        Optional<Held> h = read(stack);
        if (h.isEmpty() || look(h.get().form().itemModel()).equals(String.valueOf(stack.getItemMeta().getItemModel()))) return false;
        setForm(stack, h.get().form());
        return true;
    }

    /** The held weapon looks like {@code formId} for now, its rules stay; {@link #refreshLooks} puts it right again. */
    public void showLook(Player p, String formId) {
        held(p).flatMap(h -> h.weapon().form(formId)).ifPresent(f -> {
            ItemStack stack = p.getInventory().getItemInMainHand();
            ItemMeta meta = stack.getItemMeta();
            meta.setItemModel(NamespacedKey.fromString(look(f.itemModel())));
            stack.setItemMeta(meta);
            p.getInventory().setItemInMainHand(stack);
        });
    }

    /** Switch an existing weapon item to another form in place (keeps everything else on the item). */
    public void setForm(ItemStack stack, WeaponForm form) {
        ItemMeta meta = stack.getItemMeta();
        applyForm(meta, form);
        stack.setItemMeta(meta);
    }

    public Optional<Held> read(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return Optional.empty();
        PersistentDataContainer pdc = stack.getItemMeta().getPersistentDataContainer();
        String id = pdc.get(WEAPON_ID, PersistentDataType.STRING);
        if (id == null) return Optional.empty();
        Optional<WeaponDefinition> weapon = registry.get(id);
        if (weapon.isEmpty()) return Optional.empty();
        String formId = pdc.get(FORM, PersistentDataType.STRING);
        WeaponForm form = weapon.get().form(formId == null ? "" : formId).orElse(weapon.get().defaultForm());
        return Optional.of(new Held(weapon.get(), form, stack));
    }

    public Optional<Held> held(Player p) {
        return read(p.getInventory().getItemInMainHand());
    }
}
