package com.wjx.forge.projectexa.gui.container;

import com.wjx.forge.projectexa.Main;
import com.wjx.forge.projectexa.commands.CommandReloadEMC;
import com.wjx.forge.projectexa.commands.Permissions;
import com.wjx.forge.projectexa.net.PacketHandler;
import com.wjx.forge.projectexa.net.packets.to_client.PacketEmcPricingPage;
import com.wjx.forge.projectexa.registries.MenuTypes;
import moze_intel.projecte.PEPermissions;
import moze_intel.projecte.api.nss.NSSItem;
import moze_intel.projecte.api.nss.NormalizedSimpleStack;
import moze_intel.projecte.api.proxy.IEMCProxy;
import moze_intel.projecte.config.CustomEMCParser;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

public final class ContainerEmcPricing extends ContainerBase {
    public static final int INVENTORY_Y = 131;
    public static final int PAGE_SIZE = 7;
    private static final int MAX_ITEM_KEY_LENGTH = 8192;

    // One list per logical server, shared by operators and kept when they close the menu.
    private static final Map<MinecraftServer, Map<NormalizedSimpleStack, PendingChange>> PENDING =
            Collections.synchronizedMap(new WeakHashMap<>());

    private int page;
    private int total;
    private List<Change> changes = List.of();
    private Component status = Component.empty();

    public ContainerEmcPricing(int id, Inventory inventory) {
        super(MenuTypes.EMC_PRICING.get(), id, inventory);
        addPlayerInventory(8, INVENTORY_Y);
    }

    public static boolean canEdit(CommandSourceStack source) {
        return PEPermissions.COMMAND.test(source) && PEPermissions.COMMAND_SET_EMC.test(source)
                && Permissions.RELOAD_EMC.test(source);
    }

    @Override
    public boolean stillValid(Player player) {
        return player == playerInv.player
                && (!(player instanceof ServerPlayer serverPlayer) || canEdit(serverPlayer.createCommandSourceStack()));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = tryGetSlot(index);
        if (slot == null || !slot.hasItem() || !stillValid(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int mainInventorySize = 27;
        boolean moved = index < mainInventorySize
                ? moveItemStackTo(stack, mainInventorySize, slots.size(), false)
                : moveItemStackTo(stack, 0, mainInventorySize, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return original;
    }

    public void showPage(ServerPlayer player, int requestedPage) {
        var pending = pending(player.server);
        page = Math.max(0, Math.min(requestedPage, lastPage(pending.size())));
        List<Change> entries = pending.values().stream().skip((long) page * PAGE_SIZE).limit(PAGE_SIZE)
                .map(PendingChange::change).toList();
        PacketHandler.sendTo(new PacketEmcPricingPage(containerId, page, pending.size(), entries, status), player);
    }

    public void record(ServerPlayer player, ItemStack stack, long price, boolean reload) {
        if (stack.isEmpty() || price < 0) {
            report(player, "invalid");
            return;
        }

        ItemStack target = stack.copyWithCount(1);
        NSSItem key = NSSItem.createItem(target.getItem(), target.getTag());
        String serialized = key.json();
        if (serialized.length() > MAX_ITEM_KEY_LENGTH) {
            report(player, "invalid");
            return;
        }

        var pending = pending(player.server);
        try {
            long oldPrice = IEMCProxy.INSTANCE.getValue(target);
            Long previousOverride = configuredPrice(key);
            PendingChange existing = pending.get(key);
            if (existing != null && Objects.equals(previousOverride, existing.change().newPrice())) {
                previousOverride = existing.previousOverride();
            }
            CustomEMCParser.addToFile(serialized, price);
            pending.put(key, new PendingChange(new Change(target, oldPrice, price), previousOverride));
        } catch (RuntimeException error) {
            Main.Logger.error("Could not record a custom EMC value", error);
            report(player, "record_failed");
            return;
        }
        if (reload) {
            reload(player);
        } else {
            status = message("recorded");
            updateViewers(player.server);
        }
    }

    public void cancel(ServerPlayer player, ItemStack stack, long expectedPrice) {
        if (stack.isEmpty()) {
            return;
        }
        NSSItem key = NSSItem.createItem(stack.getItem(), stack.getTag());
        var pending = pending(player.server);
        PendingChange entry = pending.get(key);
        if (entry == null || entry.change().newPrice() != expectedPrice) {
            showPage(player, page);
            return;
        }

        try {
            // A ProjectE command may have changed this override after it was recorded here.
            if (Objects.equals(configuredPrice(key), expectedPrice)) {
                if (entry.previousOverride() == null) {
                    CustomEMCParser.removeFromFile(key.json());
                } else {
                    CustomEMCParser.addToFile(key.json(), entry.previousOverride());
                }
            }
        } catch (RuntimeException error) {
            Main.Logger.error("Could not cancel a pending EMC change", error);
            report(player, "cancel_failed");
            return;
        }
        pending.remove(key);
        status = message("cancelled");
        updateViewers(player.server);
    }

    private static @Nullable Long configuredPrice(NormalizedSimpleStack key) {
        for (var entry : CustomEMCParser.currentEntries.entries) {
            if (entry.item.equals(key)) {
                return entry.emc;
            }
        }
        return null;
    }

    public void reload(ServerPlayer player) {
        boolean reloaded = CommandReloadEMC.reload(player.createCommandSourceStack().withSuppressedOutput()) != 0;
        if (!reloaded || !pending(player.server).isEmpty()) {
            report(player, "reload_failed");
        } else {
            report(player, "reloaded");
        }
    }

    public static void onReload(MinecraftServer server) {
        var pending = pending(server);
        for (var entry : CustomEMCParser.currentEntries.entries) {
            PendingChange change = pending.get(entry.item);
            if (change != null && change.change().newPrice() == entry.emc) {
                pending.remove(entry.item);
            }
        }
        updateViewers(server);
    }

    private static Map<NormalizedSimpleStack, PendingChange> pending(MinecraftServer server) {
        return PENDING.computeIfAbsent(server, ignored -> new LinkedHashMap<>());
    }

    private static void updateViewers(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.containerMenu instanceof ContainerEmcPricing menu && menu.stillValid(player)) {
                menu.showPage(player, menu.page);
            }
        }
    }

    private void report(ServerPlayer player, String key) {
        status = message(key);
        showPage(player, page);
    }

    private static Component message(String key) {
        return Component.translatable("gui.projectexa.emc_pricing." + key);
    }

    public void acceptPage(int page, int total, List<Change> changes, Component status) {
        this.page = page;
        this.total = total;
        this.changes = changes;
        this.status = status;
    }

    public int page() {
        return page;
    }

    public int total() {
        return total;
    }

    public static int lastPage(int total) {
        return Math.max(0, (total - 1) / PAGE_SIZE);
    }

    public List<Change> changes() {
        return changes;
    }

    public Component status() {
        return status;
    }

    public record Change(ItemStack item, long oldPrice, long newPrice) {}

    private record PendingChange(Change change, @Nullable Long previousOverride) {}
}
