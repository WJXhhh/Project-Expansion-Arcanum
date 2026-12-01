package com.wjx.forge.projectexa.net.packets.to_client;

import com.wjx.forge.projectexa.gui.container.ContainerEmcPricing;
import com.wjx.forge.projectexa.gui.container.ContainerEmcPricing.Change;
import com.wjx.forge.projectexa.net.packets.IPacket;
import io.netty.handler.codec.DecoderException;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;

public record PacketEmcPricingPage(int containerId, int page, int total, List<Change> changes, Component status)
        implements IPacket {
    @Override
    public void handle(NetworkEvent.Context context) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof ContainerEmcPricing menu && menu.containerId == containerId) {
            menu.acceptPage(page, total, changes, status);
        }
    }

    @Override
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(containerId);
        buffer.writeVarInt(page);
        buffer.writeVarInt(total);
        buffer.writeVarInt(changes.size());
        for (Change change : changes) {
            buffer.writeItemStack(change.item(), false);
            buffer.writeLong(change.oldPrice());
            buffer.writeLong(change.newPrice());
            buffer.writeBoolean(change.reset());
        }
        buffer.writeComponent(status);
    }

    public static PacketEmcPricingPage decode(FriendlyByteBuf buffer) {
        int containerId = buffer.readVarInt();
        int page = buffer.readVarInt();
        int total = buffer.readVarInt();
        int size = buffer.readVarInt();
        if (size < 0 || size > ContainerEmcPricing.PAGE_SIZE) {
            throw new DecoderException("Invalid EMC pricing page size: " + size);
        }
        List<Change> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            entries.add(new Change(buffer.readItem(), buffer.readLong(), buffer.readLong(), buffer.readBoolean()));
        }
        return new PacketEmcPricingPage(containerId, page, total, entries, buffer.readComponent());
    }
}
