package com.wjx.forge.projectexa.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.wjx.forge.projectexa.Main;
import com.wjx.forge.projectexa.gui.container.ContainerEmcPricing;
import com.wjx.forge.projectexa.net.packets.to_client.PacketEmcPricingReload.Stage;
import com.wjx.forge.projectexa.util.Lang;
import moze_intel.projecte.api.nss.AbstractNSSTag;
import moze_intel.projecte.config.CustomEMCParser;
import moze_intel.projecte.emc.EMCMappingHandler;
import moze_intel.projecte.network.PacketHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;

import java.util.function.Consumer;

public final class CommandReloadEMC {

    private CommandReloadEMC() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> getArguments() {
        return Commands.literal("reloadEMC")
                .requires(Permissions.RELOAD_EMC)
                .executes(ctx -> reload(ctx.getSource()));
    }

    public static int reload(CommandSourceStack source) {
        return reloadWithProgress(source, stage -> {}) >= 0 ? 1 : 0;
    }

    /** Returns the server reload time in milliseconds, or -1 if the reload failed. */
    public static long reloadWithProgress(CommandSourceStack source, Consumer<Stage> reportStage) {
        MinecraftServer server = source.getServer();
        long startTime = Util.getMillis();
        try {
            AbstractNSSTag.clearCreatedTags();
            CustomEMCParser.init();
            reportStage.accept(Stage.MAPPING);
            EMCMappingHandler.map(
                    server.getServerResources().managers(),
                    server.registryAccess(),
                    server.getResourceManager()
            );
            reportStage.accept(Stage.SYNCING);
            PacketHandler.sendFragmentedEmcPacketToAll();
            ContainerEmcPricing.onReload(server);

            int mappedValues = EMCMappingHandler.getEmcMapSize();
            long elapsedTime = Util.getMillis() - startTime;
            source.sendSuccess(
                    () -> Lang.Commands.RELOAD_EMC_SUCCESS.translateColored(ChatFormatting.GREEN, mappedValues, elapsedTime),
                    true
            );
            return elapsedTime;
        } catch (Throwable error) {
            Main.Logger.error("Error calculating EMC values during fast EMC reload", error);
            source.sendFailure(Lang.Commands.RELOAD_EMC_FAIL.translateColored(ChatFormatting.RED));
            return -1;
        }
    }
}
