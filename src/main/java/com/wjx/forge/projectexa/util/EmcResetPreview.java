package com.wjx.forge.projectexa.util;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.wjx.forge.projectexa.mixin.EmcMappingHandlerAccessor;
import moze_intel.projecte.api.ItemInfo;
import moze_intel.projecte.api.mapper.collector.IMappingCollector;
import moze_intel.projecte.api.nss.NSSItem;
import moze_intel.projecte.api.nss.NSSFake;
import moze_intel.projecte.api.nss.NSSTag;
import moze_intel.projecte.api.nss.NormalizedSimpleStack;
import moze_intel.projecte.api.proxy.IEMCProxy;
import moze_intel.projecte.config.CustomEMCParser;
import moze_intel.projecte.config.ProjectEConfig;
import moze_intel.projecte.emc.EMCMappingHandler;
import moze_intel.projecte.emc.SimpleGraphMapper;
import moze_intel.projecte.emc.arithmetic.HiddenBigFractionArithmetic;
import moze_intel.projecte.emc.collector.LongToBigFractionCollector;
import moze_intel.projecte.emc.generator.BigFractionToLongGenerator;
import moze_intel.projecte.emc.mappers.CustomEMCMapper;
import moze_intel.projecte.emc.pregenerated.PregeneratedEMC;
import moze_intel.projecte.shaded.org.apache.commons.math3.fraction.BigFraction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class EmcResetPreview {
    private static final ThreadLocal<Map<ItemInfo, Long>> ACTIVE_VALUES = new ThreadLocal<>();

    private EmcResetPreview() {}

    public static long calculate(MinecraftServer server, ItemStack target, NSSItem skippedOverride) {
        Map<ItemInfo, Long> values = new HashMap<>();
        // A normal remap starts with an empty EMC lookup. Keep that lookup local
        // and use it again to apply the normal NBT processors to the preview result.
        ACTIVE_VALUES.set(values);
        try {
            for (var entry : generate(server, skippedOverride).entrySet()) {
                if (entry.getKey() instanceof NSSItem item && entry.getValue() > 0) {
                    ItemInfo info = ItemInfo.fromNSS(item);
                    if (info != null) {
                        values.put(info, entry.getValue());
                    }
                }
            }
            return IEMCProxy.INSTANCE.getValue(target);
        } finally {
            ACTIVE_VALUES.remove();
            NSSFake.resetNamespace();
        }
    }

    public static @Nullable Map<ItemInfo, Long> activeValues() {
        return ACTIVE_VALUES.get();
    }

    private static Map<NormalizedSimpleStack, Long> generate(MinecraftServer server, NSSItem skippedOverride) {
        try (var config = CommentedFileConfig.builder(ProjectEConfig.CONFIG_DIR.resolve("mapping.toml")).build()) {
            config.load();
            Map<NormalizedSimpleStack, Long> pregenerated = new HashMap<>();
            var pregeneratedFile = Path.of("config", "ProjectE", "pregenerated_emc.json").toFile();
            if (Boolean.TRUE.equals(config.get("general.pregenerate")) && pregeneratedFile.canRead()
                    && PregeneratedEMC.tryRead(pregeneratedFile, pregenerated)) {
                return pregenerated;
            }

            var graph = new SimpleGraphMapper<NormalizedSimpleStack, BigFraction, HiddenBigFractionArithmetic>(
                    new HiddenBigFractionArithmetic());
            var collector = new LongToBigFractionCollector<>(graph);
            var resources = server.getServerResources().managers();
            for (var mapper : EmcMappingHandlerAccessor.projectexa$getMappers()) {
                if (!EMCMappingHandler.getOrSetDefault(config, "enabledMappers." + mapper.getName(),
                        mapper.getDescription(), mapper.isAvailable())) {
                    continue;
                }
                if (mapper.getClass() == CustomEMCMapper.class) {
                    addCustomValues(collector, skippedOverride);
                } else {
                    mapper.addMappings(collector, config, resources, server.registryAccess(), server.getResourceManager());
                }
            }
            collector.finishCollection();
            return new BigFractionToLongGenerator<>(graph).generateValues();
        }
    }

    private static void addCustomValues(IMappingCollector<NormalizedSimpleStack, Long> collector,
                                        NSSItem skippedOverride) {
        for (var entry : CustomEMCParser.currentEntries.entries) {
            if (entry.item.equals(skippedOverride)) {
                continue;
            }
            collector.setValueBefore(entry.item, entry.emc);
            if (entry.item instanceof NSSTag tag) {
                tag.forEachElement(element -> collector.setValueBefore(element, entry.emc));
            }
        }
    }
}
