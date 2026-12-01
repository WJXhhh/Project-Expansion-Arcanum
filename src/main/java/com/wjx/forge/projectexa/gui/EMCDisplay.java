package com.wjx.forge.projectexa.gui;

import com.wjx.forge.projectexa.Main;
import com.wjx.forge.projectexa.config.Config;
import com.wjx.forge.projectexa.config.ClientConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import com.wjx.forge.projectexa.util.EMCFormat;
import moze_intel.projecte.api.capabilities.PECapabilities;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.math.BigInteger;

@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Main.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class EMCDisplay {
    private static BigInteger emc = BigInteger.ZERO;
    private static final BigInteger[] history = new BigInteger[]{BigInteger.ZERO, BigInteger.ZERO};
    private static BigInteger lastEMC = BigInteger.ZERO;
    private static int tick = 0;
    private static boolean openEditor;

    private static @Nullable
    LocalPlayer getPlayer() {
        return Minecraft.getInstance().player;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && openEditor) {
            openEditor = false;
            Minecraft.getInstance().setScreen(new Editor());
        }
        if (!Config.emcDisplay.get()) return;
        LocalPlayer player = getPlayer();
        tick++;
        if (event.phase == TickEvent.Phase.END && player != null && tick >= 20) {
            tick = 0;
            player.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY).ifPresent((provider) -> {
                emc = provider.getEmc();
                history[1] = history[0];
                history[0] = emc.subtract(lastEMC);
                lastEMC = emc;
            });
        }
    }

    private static void reset() {
        emc = lastEMC = BigInteger.ZERO;
        tick = 0;
    }

    @SubscribeEvent
    public static void clientDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        if (!Config.emcDisplay.get()) return;
        reset();
    }

    @SubscribeEvent
    public static void onWorldUnload(LevelEvent.Unload event) {
        if (!Config.emcDisplay.get()) return;
        reset();
    }

    @SubscribeEvent
    public static void registerCommands(RegisterClientCommandsEvent event) {
        var dispatcher = event.getDispatcher();
        for (String root : new String[]{"pex", "projectexa", "projectexpansion", "px"}) {
            dispatcher.register(net.minecraft.commands.Commands.literal(root)
                    .then(net.minecraft.commands.Commands.literal("emcdisplay").executes(context -> {
                        openEditor = true;
                        return 1;
                    })));
        }
    }

    @Mod.EventBusSubscriber(modid = Main.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class OverlayRegistration {
        @SubscribeEvent
        public static void register(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("emc_display", (gui, graphics, partialTick, width, height) -> {
                Minecraft mc = Minecraft.getInstance();
                if (Config.emcDisplay.get() && !mc.options.hideGui && !(mc.screen instanceof Editor)) {
                    draw(graphics, width, height);
                }
            });
        }
    }

    private static String text() {
        BigInteger avg = history[0].add(history[1]);
        String str = EMCFormat.format(emc);
        if (!avg.equals(BigInteger.ZERO)) str += " " + (avg.signum() > 0 ? (ChatFormatting.GREEN + "+") : (ChatFormatting.RED + "-")) + EMCFormat.format(avg.abs()) + "/s";
        return "EMC: " + str;
    }

    private static int x(int width, int textWidth) {
        return (ClientConfig.EMC_DISPLAY_POSITION.get().name().endsWith("RIGHT") ? width - textWidth : 0)
                + ClientConfig.EMC_DISPLAY_OFFSET_X.get();
    }

    private static int y(int height) {
        return (ClientConfig.EMC_DISPLAY_POSITION.get().name().startsWith("BOTTOM") ? height - 9 : 0)
                + ClientConfig.EMC_DISPLAY_OFFSET_Y.get();
    }

    private static void draw(GuiGraphics graphics, int width, int height) {
        var font = Minecraft.getInstance().font;
        String label = text();
        graphics.drawString(font, label, x(width, font.width(label)), y(height), 0xFFFFFF, true);
    }

    private static class Editor extends Screen {
        private boolean dragging;
        private int grabX, grabY;

        private Editor() { super(Component.translatable("gui.projectexa.emc_display_editor")); }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics);
            graphics.drawCenteredString(font, Component.translatable("gui.projectexa.emc_display_drag"), width / 2, height / 2 - 20, 0xFFFFFF);
            draw(graphics, width, height);
            super.render(graphics, mouseX, mouseY, partialTick);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            int left = x(width, font.width(text())), top = y(height);
            if (button == 0 && mouseX >= left && mouseX < left + font.width(text()) && mouseY >= top && mouseY < top + 9) {
                dragging = true;
                grabX = (int) mouseX - left;
                grabY = (int) mouseY - top;
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            if (dragging && button == 0) {
                int textWidth = font.width(text());
                int left = Math.max(0, Math.min(width - textWidth, (int) mouseX - grabX));
                int top = Math.max(0, Math.min(height - 9, (int) mouseY - grabY));
                boolean right = left + textWidth / 2 > width / 2;
                boolean bottom = top + 4 > height / 2;
                ClientConfig.EMC_DISPLAY_POSITION.set(bottom ? (right ? ClientConfig.Position.BOTTOM_RIGHT : ClientConfig.Position.BOTTOM_LEFT)
                        : (right ? ClientConfig.Position.TOP_RIGHT : ClientConfig.Position.TOP_LEFT));
                ClientConfig.EMC_DISPLAY_OFFSET_X.set(left - (right ? width - textWidth : 0));
                ClientConfig.EMC_DISPLAY_OFFSET_Y.set(top - (bottom ? height - 9 : 0));
                return true;
            }
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }

        @Override
        public boolean mouseReleased(double mouseX, double mouseY, int button) {
            if (button == 0 && dragging) {
                dragging = false;
                ClientConfig.SPEC.save();
                return true;
            }
            return super.mouseReleased(mouseX, mouseY, button);
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }
}
