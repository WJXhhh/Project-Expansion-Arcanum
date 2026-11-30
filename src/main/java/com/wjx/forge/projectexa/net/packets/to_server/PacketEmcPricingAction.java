package com.wjx.forge.projectexa.net.packets.to_server;

import com.wjx.forge.projectexa.gui.container.ContainerEmcPricing;
import com.wjx.forge.projectexa.net.packets.IPacket;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

public record PacketEmcPricingAction(int containerId, Action action, int page, ItemStack target, long price)
        implements IPacket {
    public static PacketEmcPricingAction page(int containerId, int page) {
        return new PacketEmcPricingAction(containerId, Action.PAGE, page, ItemStack.EMPTY, 0);
    }

    public static PacketEmcPricingAction reload(int containerId) {
        return new PacketEmcPricingAction(containerId, Action.RELOAD, 0, ItemStack.EMPTY, 0);
    }

    public static PacketEmcPricingAction record(int containerId, ItemStack target, long price, boolean reload) {
        return new PacketEmcPricingAction(containerId, reload ? Action.RECORD_AND_RELOAD : Action.RECORD,
                0, target, price);
    }

    public static PacketEmcPricingAction cancel(int containerId, ItemStack target, long price) {
        return new PacketEmcPricingAction(containerId, Action.CANCEL, 0, target, price);
    }

    @Override
    public void handle(NetworkEvent.Context context) {
        ServerPlayer player = context.getSender();
        if (player == null || !(player.containerMenu instanceof ContainerEmcPricing menu)
                || menu.containerId != containerId || !menu.stillValid(player)) {
            return;
        }
        switch (action) {
            case PAGE -> menu.showPage(player, page);
            case RELOAD -> menu.reload(player);
            case RECORD, RECORD_AND_RELOAD -> menu.record(player, target, price, action == Action.RECORD_AND_RELOAD);
            case CANCEL -> menu.cancel(player, target, price);
        }
    }

    @Override
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(containerId);
        buffer.writeEnum(action);
        switch (action) {
            case PAGE -> buffer.writeVarInt(page);
            case RELOAD -> {}
            case RECORD, RECORD_AND_RELOAD, CANCEL -> {
                buffer.writeItemStack(target, false);
                buffer.writeLong(price);
            }
        }
    }

    public static PacketEmcPricingAction decode(FriendlyByteBuf buffer) {
        int containerId = buffer.readVarInt();
        return switch (buffer.readEnum(Action.class)) {
            case PAGE -> page(containerId, buffer.readVarInt());
            case RELOAD -> reload(containerId);
            case RECORD -> record(containerId, buffer.readItem(), buffer.readLong(), false);
            case RECORD_AND_RELOAD -> record(containerId, buffer.readItem(), buffer.readLong(), true);
            case CANCEL -> cancel(containerId, buffer.readItem(), buffer.readLong());
        };
    }

    public enum Action {
        PAGE, RELOAD, RECORD, RECORD_AND_RELOAD, CANCEL
    }
}
