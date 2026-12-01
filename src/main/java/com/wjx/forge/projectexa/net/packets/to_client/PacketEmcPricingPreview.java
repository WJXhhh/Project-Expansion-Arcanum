package com.wjx.forge.projectexa.net.packets.to_client;

import com.wjx.forge.projectexa.gui.container.ContainerEmcPricing;
import com.wjx.forge.projectexa.net.packets.IPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

public record PacketEmcPricingPreview(int containerId, long requestId, long price) implements IPacket {
    public static final long FAILED = -1;
    public static final long DENIED = -2;

    @Override
    public void handle(NetworkEvent.Context context) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof ContainerEmcPricing menu && menu.containerId == containerId) {
            menu.acceptPreview(this);
        }
    }

    @Override
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(containerId);
        buffer.writeLong(requestId);
        buffer.writeLong(price);
    }

    public static PacketEmcPricingPreview decode(FriendlyByteBuf buffer) {
        return new PacketEmcPricingPreview(buffer.readVarInt(), buffer.readLong(), buffer.readLong());
    }
}
