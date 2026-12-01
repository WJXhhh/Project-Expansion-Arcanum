package com.wjx.forge.projectexa.events;

import com.wjx.forge.projectexa.Main;
import com.wjx.forge.projectexa.block.BlockCompactSun;
import com.wjx.forge.projectexa.registries.DamageSources;
import com.wjx.forge.projectexa.registries.DamageTypes;
import com.wjx.forge.projectexa.registries.Items;
import com.wjx.forge.projectexa.util.EffectHelper;
import com.wjx.forge.projectexa.util.SunExposureHelper;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

@Mod.EventBusSubscriber(modid = Main.MOD_ID)
public class ServerEvents {
    static ArrayList<SunExposureTimer> timers = new ArrayList<>();
    private static final ResourceLocation BLINDED_BY_THE_LIGHT = Main.rl("blinded_by_the_light");
    private static final double SUN_VIEW_DISTANCE = 10.0;

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if(event.phase != TickEvent.Phase.START) return;

        for (ServerPlayer player: event.getServer().getPlayerList().getPlayers()) {
            handleSunExposure(event, player);
            handleWeighedDown(event, player);
        }
    }

    private static void handleWeighedDown(TickEvent.ServerTickEvent event, ServerPlayer player) {
        if(SunExposureHelper.wearingAllProtectiveArmor(player)) return;

        int protectionLevel = SunExposureHelper.getProtectionAmount(player);
        boolean hasCompactSun = player.isHolding(Items.COMPACT_SUN.get());
        if(!hasCompactSun) {
            for (ItemStack stack : player.getInventory().items) {
                if (stack.getItem() == Items.COMPACT_SUN.get()) {
                    hasCompactSun = true;
                    break;
                }
            }
        }

        if (hasCompactSun) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 3 - protectionLevel, false, false));
        }
    }

    private static int getFireTime(ServerPlayer player) {
        int time = 10;
        int protectionLevel = SunExposureHelper.getProtectionAmount(player);
        if (protectionLevel > 0) {
            time -= 2 + (2 * protectionLevel);
        }

        return time;
    }

    private static boolean isSunRayLoaded(ServerPlayer player) {
        Vec3 eye = player.getEyePosition(0.0F);
        Vec3 target = eye.add(player.getViewVector(0.0F).scale(SUN_VIEW_DISTANCE));
        // Block traversal extends both endpoints slightly. The ray is shorter than a chunk.
        Vec3 start = eye.lerp(target, -1.0E-7);
        Vec3 end = target.lerp(eye, -1.0E-7);
        int startX = SectionPos.blockToSectionCoord(start.x);
        int startZ = SectionPos.blockToSectionCoord(start.z);
        int endX = SectionPos.blockToSectionCoord(end.x);
        int endZ = SectionPos.blockToSectionCoord(end.z);
        ServerChunkCache chunks = player.serverLevel().getChunkSource();
        return chunks.getChunkNow(startX, startZ) != null
                && (startX == endX || chunks.getChunkNow(endX, startZ) != null)
                && (startZ == endZ || chunks.getChunkNow(startX, endZ) != null)
                && (startX == endX || startZ == endZ || chunks.getChunkNow(endX, endZ) != null);
    }

    private static void handleSunExposure(TickEvent.ServerTickEvent event, ServerPlayer player) {
        Set<SunExposureTimer> toRemove = new HashSet<>();
        HitResult result = isSunRayLoaded(player) ? player.pick(SUN_VIEW_DISTANCE, 0.0F, false) : null;
        DamageSources damage = DamageSources.fromServer(event.getServer());
        if(result instanceof BlockHitResult hit) {
            Block block = player.level().getBlockState(hit.getBlockPos()).getBlock();
            if (block instanceof BlockCompactSun) {
                SunExposureTimer timer = SunExposureTimer.addOrIncrement(player, block);
                if (timer.over()) {
                    if(!SunExposureHelper.wearingAllProtectiveArmor(player)) {
                        player.addEffect(EffectHelper.create(MobEffects.DARKNESS, 50, 0, false, false));
                        // we don't want them taking fire damage while looking
                        player.addEffect(EffectHelper.create(MobEffects.FIRE_RESISTANCE, 2, 0, false, false));
                        player.setRemainingFireTicks(2);
                        if(timer.time() % 15 == 0) {
                            float playerMaxHealth = player.getMaxHealth();
                            // deal 40% of the player's max health (4 hearts for 20) in damage every 15 ticks
                            player.hurt(damage.stareAtSun(), playerMaxHealth * 0.4f);
                        }
                        Advancement advancement = event.getServer().getAdvancements().getAdvancement(BLINDED_BY_THE_LIGHT);
                        if (advancement != null) {
                            player.getAdvancements().award(advancement, "blinded_by_the_light");
                        }
                    }
                }
            } else {
                for (SunExposureTimer timer : timers) {
                    if (timer.player == player) {
                        toRemove.add(timer);
                    }
                }
            }
        } else {
            for (SunExposureTimer timer : timers) {
                if (timer.player == player) {
                    toRemove.add(timer);
                }
            }
        }

        if (!toRemove.isEmpty()) {
            boolean applyEffects = toRemove.stream().anyMatch(SunExposureTimer::over);
            timers.removeAll(toRemove);
            if (applyEffects) {
                int fireTime = getFireTime(player);
                player.setSecondsOnFire(fireTime);
            }
        }
    }

    public record SunExposureTimer(int time, ServerPlayer player, Block block) {
        public void increment() {
            SunExposureTimer newTimer = new SunExposureTimer(time + 1, player, block);
            timers.remove(this);
            timers.add(newTimer);
        }

        public void reset() {
            timers.remove(this);
        }

        public boolean over() {
            return time >= 60;
        }

        public static SunExposureTimer addOrIncrement(ServerPlayer player, Block block) {
            for (SunExposureTimer timer: timers) {
                if (timer.player == player && timer.block == block) {
                    timer.increment();
                    return timer;
                }
            }
            SunExposureTimer newTimer = new SunExposureTimer(1, player, block);
            timers.add(newTimer);
            return newTimer;
        }
    }
}
