package com.wjx.forge.projectexa.gui;

import com.wjx.forge.projectexa.gui.container.ContainerEmcPricing;
import com.wjx.forge.projectexa.mixin.NBTManagerAccessor;
import moze_intel.projecte.api.ItemInfo;
import moze_intel.projecte.api.nbt.INBTProcessor;
import moze_intel.projecte.api.nss.NSSItem;
import moze_intel.projecte.api.proxy.IEMCProxy;
import moze_intel.projecte.config.NBTProcessorConfig;
import moze_intel.projecte.gameObjs.PETags;
import moze_intel.projecte.utils.ItemHelper;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Explains why a custom EMC value is unlikely to work as expected for a stack.
 *
 * <p>ProjectE stores a value for the exact NBT of a stack. When a real stack's NBT differs, the lookup falls
 * back to the bare item, and the enabled NBT processors are then applied on top of whichever value matched.
 * The processor settings are synced from the server, so these checks match what players will see.</p>
 */
public final class EmcPricingWarnings {
    private static final int COMPLEX_TAGS = 48;
    private static final int COMPLEX_DEPTH = 5;
    private static final int MAX_LISTED = 3;
    private static final int MAX_SCAN_DEPTH = 16;
    private static final int MAX_LIST_SCAN = 256;
    private static final int MAX_MEASURED_TAGS = 10_000;
    private static final int MAX_PATH_LENGTH = 24;
    private static final Set<String> ROOT_KEYS = Set.of("Damage", "display", "RepairCost");

    private EmcPricingWarnings() {}

    public enum Severity { ERROR, WARNING, INFO }

    public record Warning(Severity severity, Component title, Component detail) {}

    public static List<Warning> check(ItemStack target, long price, boolean reset) {
        List<Warning> warnings = new ArrayList<>();
        CompoundTag tag = target.getTag();
        // ProjectE treats an empty tag as no NBT at all.
        if (target.isEmpty() || tag == null || tag.isEmpty()) {
            return warnings;
        }

        int keyLength = NSSItem.createItem(target.getItem(), tag).json().length();
        if (keyLength > ContainerEmcPricing.MAX_ITEM_KEY_LENGTH) {
            warnings.add(warning(Severity.ERROR, "key_too_long", number(keyLength),
                    number(ContainerEmcPricing.MAX_ITEM_KEY_LENGTH)));
        }
        if (reset) {
            // Resetting removes the override, so the matching problems below no longer apply.
            return warnings;
        }

        long bareValue = IEMCProxy.INSTANCE.getValue(new ItemStack(target.getItem()));
        Component fallback = bareValue > 0 ? text("fallback.value", number(bareValue)) : text("fallback.none");
        if (price == 0) {
            if (bareValue > 0) {
                warnings.add(warning(Severity.WARNING, "disable_nbt", fallback));
            }
            return warnings;
        }
        if (price > 0) {
            checkProcessors(target, price, warnings);
        }

        List<Component> changing = findChangingData(tag);
        int[] size = new int[2];
        measure(tag, 0, size);
        boolean complex = size[0] - 1 > COMPLEX_TAGS || size[1] > COMPLEX_DEPTH;
        boolean stripped = bareValue > 0 && checkStrippedNbt(ItemInfo.fromStack(target), fallback, warnings);
        if (!changing.isEmpty()) {
            warnings.add(warning(Severity.WARNING, "volatile", join(changing, changing.size()), fallback));
        }
        if (complex) {
            warnings.add(warning(Severity.WARNING, "complex", number(size[0] - 1), number(size[1]), fallback));
        }
        if (changing.isEmpty() && !complex && !stripped) {
            warnings.add(warning(Severity.INFO, "has_nbt", fallback));
        }
        warnings.sort(Comparator.comparing(Warning::severity));
        return warnings;
    }

    /**
     * Checks whether ProjectE's transmutation table strips this item's NBT when no exact-NBT EMC entry matches.
     * When the bare item has EMC, any unmatched variant burns for the bare value and loses its NBT permanently.
     */
    private static boolean checkStrippedNbt(ItemInfo info, Component fallback, List<Warning> warnings) {
        CompoundTag tag = info.getNBT();
        if (tag == null || tag.isEmpty() || info.is(PETags.Items.NBT_WHITELIST)) {
            return false;
        }
        CompoundTag relevant = tag.copy();
        relevant.remove("Damage");
        if (relevant.isEmpty()) {
            return false;
        }
        List<CompoundTag> persistentNBT = new ArrayList<>();
        try {
            for (INBTProcessor processor : NBTManagerAccessor.projectexa$getProcessors()) {
                if (NBTProcessorConfig.isEnabled(processor) && processor.hasPersistentNBT()
                        && NBTProcessorConfig.hasPersistent(processor)) {
                    CompoundTag kept = processor.getPersistentNBT(info);
                    if (kept != null) {
                        persistentNBT.add(kept);
                    }
                }
            }
        } catch (RuntimeException error) {
            return false;
        }
        CompoundTag kept = ItemHelper.recombineNBT(persistentNBT);
        if (kept != null) {
            kept = kept.copy();
            kept.remove("Damage");
            if (relevant.equals(kept)) {
                return false;
            }
        }
        boolean strippedEnchant = (relevant.contains("StoredEnchantments")
                && (kept == null || !kept.contains("StoredEnchantments")))
                || (relevant.contains("Enchantments") && (kept == null || !kept.contains("Enchantments")));
        warnings.add(warning(Severity.WARNING, strippedEnchant ? "enchant_stripped" : "nbt_stripped", fallback));
        return true;
    }

    /** Runs the enabled NBT processors the same way ProjectE does when it resolves this stack. */
    private static void checkProcessors(ItemStack target, long price, List<Warning> warnings) {
        ItemInfo info = ItemInfo.fromStack(target);
        long value = price;
        Set<String> changedBy = new LinkedHashSet<>();
        try {
            for (INBTProcessor processor : NBTManagerAccessor.projectexa$getProcessors()) {
                if (!NBTProcessorConfig.isEnabled(processor) || "DamageProcessor".equals(processor.getName())) {
                    continue;
                }
                long before = value;
                try {
                    value = processor.recalculateEMC(info, value);
                } catch (ArithmeticException overflow) {
                    break;
                }
                if (value != before) {
                    changedBy.add(processor.getName());
                }
                if (value <= 0) {
                    value = 0;
                    break;
                }
            }
        } catch (RuntimeException error) {
            // A processor from another mod failed outside a world; skip this check rather than guess.
            return;
        }
        if (changedBy.isEmpty()) {
            return;
        }
        List<Component> names = changedBy.stream().map(EmcPricingWarnings::processorName).toList();
        if (value == 0) {
            warnings.add(warning(Severity.ERROR, "processor_zero", join(names, names.size())));
        } else {
            warnings.add(warning(Severity.WARNING, "processor_adjust", join(names, names.size()), number(value)));
        }
    }

    private static List<Component> findChangingData(CompoundTag tag) {
        Map<String, String> found = new LinkedHashMap<>();
        if (tag.contains("display")) {
            found.put("display", "display");
        }
        if (tag.contains("RepairCost")) {
            found.put("repair", "RepairCost");
        }
        scan(tag, "", 0, found);
        List<Component> parts = new ArrayList<>();
        for (var entry : found.entrySet()) {
            parts.add(text("volatile." + entry.getKey()).append("(" + shorten(entry.getValue()) + ")"));
        }
        return parts;
    }

    private static void scan(Tag tag, String path, int depth, Map<String, String> found) {
        if (depth > MAX_SCAN_DEPTH) {
            return;
        }
        if (tag instanceof CompoundTag compound) {
            for (String key : compound.getAllKeys()) {
                if (depth == 0 && ROOT_KEYS.contains(key)) {
                    continue;
                }
                Tag child = compound.get(key);
                String childPath = path.isEmpty() ? key : path + "." + key;
                String category = category(key, child);
                if (category != null) {
                    found.putIfAbsent(category, childPath);
                } else {
                    scan(child, childPath, depth + 1, found);
                }
            }
        } else if (tag instanceof ListTag list) {
            for (int i = 0; i < Math.min(list.size(), MAX_LIST_SCAN); i++) {
                scan(list.get(i), path + "[" + i + "]", depth + 1, found);
            }
        }
    }

    private static String category(String key, Tag value) {
        String name = key.toLowerCase(Locale.ROOT);
        if (name.contains("uuid") || value instanceof IntArrayTag array && array.size() == 4) {
            return "uuid";
        }
        if (name.contains("emc")) {
            return "emc";
        }
        if (name.contains("energy") || name.equals("fe") || name.equals("rf") || name.equals("power")
                || name.equals("charge")) {
            return "energy";
        }
        if (name.contains("fluid") || name.equals("tank") || name.equals("tanks")) {
            return "fluid";
        }
        if (name.equals("items") || name.equals("inventory") || name.equals("contents")) {
            return "contents";
        }
        if (name.contains("time") || name.contains("tick") || name.contains("cooldown")) {
            return "time";
        }
        return null;
    }

    /** Counts tags into {@code size[0]} and the deepest nesting level into {@code size[1]}. */
    private static void measure(Tag tag, int depth, int[] size) {
        if (size[0] >= MAX_MEASURED_TAGS) {
            return;
        }
        size[0]++;
        size[1] = Math.max(size[1], depth);
        if (tag instanceof CompoundTag compound) {
            for (String key : compound.getAllKeys()) {
                measure(compound.get(key), depth + 1, size);
            }
        } else if (tag instanceof ListTag list) {
            for (Tag element : list) {
                measure(element, depth + 1, size);
            }
        }
    }

    private static Component processorName(String name) {
        String key = "gui.projectexa.emc_pricing.processor." + name;
        return I18n.exists(key) ? Component.translatable(key) : Component.literal(name);
    }

    private static Component join(List<Component> parts, int total) {
        MutableComponent joined = Component.empty();
        int shown = Math.min(parts.size(), MAX_LISTED);
        for (int i = 0; i < shown; i++) {
            if (i > 0) {
                joined.append(text("list_separator"));
            }
            joined.append(parts.get(i));
        }
        if (total > shown) {
            joined.append(text("list_more", total));
        }
        return joined;
    }

    private static String shorten(String path) {
        return path.length() <= MAX_PATH_LENGTH ? path : "…" + path.substring(path.length() - MAX_PATH_LENGTH + 1);
    }

    private static String number(long value) {
        return NumberFormat.getIntegerInstance(Locale.ROOT).format(value);
    }

    private static Warning warning(Severity severity, String key, Object... arguments) {
        return new Warning(severity, text("warning." + key), text("warning." + key + ".detail", arguments));
    }

    private static MutableComponent text(String key, Object... arguments) {
        return Component.translatable("gui.projectexa.emc_pricing." + key, arguments);
    }
}
