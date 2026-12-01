package com.wjx.forge.projectexa.net.packets.to_client;

import com.wjx.forge.projectexa.gui.container.ContainerEmcPricing;
import com.wjx.forge.projectexa.net.packets.IPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

public record PacketEmcPricingReload(int containerId, Stage stage, long elapsedMillis) implements IPacket {
    public PacketEmcPricingReload(int containerId, Stage stage) {
        this(containerId, stage, 0);
    }

    @Override
    public void handle(NetworkEvent.Context context) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof ContainerEmcPricing menu && menu.containerId == containerId) {
            menu.acceptReloadStage(stage, elapsedMillis);
        }
    }

    @Override
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(containerId);
        buffer.writeEnum(stage);
        buffer.writeVarLong(elapsedMillis);
    }

    public static PacketEmcPricingReload decode(FriendlyByteBuf buffer) {
        return new PacketEmcPricingReload(buffer.readVarInt(), buffer.readEnum(Stage.class), buffer.readVarLong());
    }

    public enum Stage {
        PREPARING(0), MAPPING(1), SYNCING(2), COMPLETE(3), FAILED(0);

        private final int completedSteps;

        Stage(int completedSteps) {
            this.completedSteps = completedSteps;
        }

        public int completedSteps() {
            return completedSteps;
        }

        public boolean isFinished() {
            return this == COMPLETE || this == FAILED;
        }
    }
}
