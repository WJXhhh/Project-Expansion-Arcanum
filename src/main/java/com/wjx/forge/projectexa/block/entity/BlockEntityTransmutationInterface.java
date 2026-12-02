package com.wjx.forge.projectexa.block.entity;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.capabilities.Capabilities;
import com.wjx.forge.projectexa.config.Config;
import com.wjx.forge.projectexa.registries.BlockEntityTypes;
import com.wjx.forge.projectexa.util.Util;
import moze_intel.projecte.api.ItemInfo;
import moze_intel.projecte.api.capabilities.IKnowledgeProvider;
import moze_intel.projecte.api.proxy.IEMCProxy;
import moze_intel.projecte.emc.nbt.NBTManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.math.BigInteger;

public class BlockEntityTransmutationInterface extends BlockEntityNBTFilterable {
    private LazyOptional<IItemHandler> itemHandlerCapability = LazyOptional.of(ItemHandler::new);
    @Nullable
    private LazyOptional<?> ae2StorageCapability;

    private ItemInfo[] knowledgeBySlot;

    public BlockEntityTransmutationInterface(BlockPos pos, BlockState state) {
        super(BlockEntityTypes.TRANSMUTATION_INTERFACE.get(), pos, state);
    }

    @Nullable
    private ServerPlayer getOnlineOwner() {
        if (owner == null || level == null || level.isClientSide || isRemoved()) return null;
        return Util.getPlayer(level, owner);
    }

    private ItemInfo[] fetchKnowledge(IKnowledgeProvider provider) {
        if (knowledgeBySlot == null) {
            knowledgeBySlot = provider.getKnowledge().toArray(new ItemInfo[0]);
        }
        return knowledgeBySlot;
    }

    private static long getAvailableCount(BigInteger balance, long itemEmc, long limit) {
        if (itemEmc <= 0 || balance.signum() <= 0) return 0;
        return balance.divide(BigInteger.valueOf(itemEmc)).min(BigInteger.valueOf(limit)).longValue();
    }

    private boolean insertEmc(ItemStack stack, long count, boolean simulate) {
        if (count <= 0 || stack.isEmpty() || !IEMCProxy.INSTANCE.hasValue(stack)) return false;
        ServerPlayer player = getOnlineOwner();
        if (player == null) return false;
        IKnowledgeProvider provider = Util.getKnowledgeProvider(player);
        if (provider == null) return false;

        ItemInfo item = ItemInfo.fromStack(stack);
        ItemInfo persistentItem = NBTManager.getPersistentInfo(item);
        if (getFilterStatus() && !persistentItem.equals(item)) return false;
        if (simulate) return true;

        BigInteger earned = BigInteger.valueOf(IEMCProxy.INSTANCE.getSellValue(stack))
                .multiply(BigInteger.valueOf(count));
        provider.setEmc(provider.getEmc().add(earned));
        if (provider.addKnowledge(stack)) {
            provider.syncKnowledgeChange(player, persistentItem, true);
        }
        provider.syncEmc(player);
        return true;
    }

    private static long extractEmc(ServerPlayer player, IKnowledgeProvider provider, ItemInfo item,
                                   long limit, boolean simulate) {
        BigInteger balance = provider.getEmc();
        long itemEmc = IEMCProxy.INSTANCE.getValue(item);
        long count = getAvailableCount(balance, itemEmc, limit);
        if (count > 0 && !simulate) {
            BigInteger cost = BigInteger.valueOf(itemEmc).multiply(BigInteger.valueOf(count));
            provider.setEmc(balance.subtract(cost));
            provider.syncEmc(player);
        }
        return count;
    }

    public static void tickServer(Level level, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        if (blockEntity instanceof BlockEntityTransmutationInterface transmutationInterface) {
            transmutationInterface.knowledgeBySlot = null;
        }
    }

    private class ItemHandler implements IItemHandler {
        @Override
        public int getSlots() {
            ServerPlayer player = getOnlineOwner();
            IKnowledgeProvider provider = player == null ? null : Util.getKnowledgeProvider(player);
            return provider == null ? 1 : fetchKnowledge(provider).length + 1;
        }

        @Nonnull
        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot <= 0) return ItemStack.EMPTY;
            ServerPlayer player = getOnlineOwner();
            IKnowledgeProvider provider = player == null ? null : Util.getKnowledgeProvider(player);
            if (provider == null) return ItemStack.EMPTY;

            ItemInfo[] knowledge = fetchKnowledge(provider);
            if (slot > knowledge.length) return ItemStack.EMPTY;
            ItemInfo item = knowledge[slot - 1];
            int count = (int) getAvailableCount(provider.getEmc(), IEMCProxy.INSTANCE.getValue(item),
                    Config.transmutationInterfaceItemCount.get());
            if (count == 0) return ItemStack.EMPTY;
            ItemStack stack = item.createStack();
            stack.setCount(count);
            return stack;
        }

        @Nonnull
        @Override
        public ItemStack insertItem(int slot, @Nonnull ItemStack stack, boolean simulate) {
            if (slot != 0 || stack.isEmpty()) return stack;
            return insertEmc(ItemHandlerHelper.copyStackWithSize(stack, 1), stack.getCount(), simulate)
                    ? ItemStack.EMPTY : stack;
        }

        @Nonnull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot <= 0 || amount <= 0) return ItemStack.EMPTY;
            ServerPlayer player = getOnlineOwner();
            if (player == null) return ItemStack.EMPTY;
            IKnowledgeProvider provider = Util.getKnowledgeProvider(player);
            if (provider == null) return ItemStack.EMPTY;

            ItemInfo[] knowledge = fetchKnowledge(provider);
            if (slot > knowledge.length) return ItemStack.EMPTY;
            ItemInfo item = knowledge[slot - 1];
            int count = (int) extractEmc(player, provider, item,
                    Math.min(amount, Config.transmutationInterfaceItemCount.get()), simulate);
            if (count == 0) return ItemStack.EMPTY;
            ItemStack stack = item.createStack();
            stack.setCount(count);
            return stack;
        }

        @Override
        public int getSlotLimit(int slot) {
            return Integer.MAX_VALUE;
        }

        @Override
        public boolean isItemValid(int slot, @Nonnull ItemStack stack) {
            return slot == 0 && IEMCProxy.INSTANCE.hasValue(stack);
        }
    }

    // Keep AE2 types out of the outer class's signatures so the mod can load without AE2.
    private final class Ae2Storage implements MEStorage {
        private static boolean matchesCapability(Capability<?> capability) {
            return capability == Capabilities.STORAGE;
        }

        private static LazyOptional<?> createCapability(BlockEntityTransmutationInterface blockEntity) {
            return LazyOptional.of(() -> blockEntity.new Ae2Storage());
        }

        @Override
        public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
            if (amount <= 0 || !(key instanceof AEItemKey itemKey)) return 0;
            return insertEmc(itemKey.toStack(), amount, mode.isSimulate()) ? amount : 0;
        }

        @Override
        public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
            if (amount <= 0 || !(key instanceof AEItemKey itemKey)) return 0;
            ServerPlayer player = getOnlineOwner();
            if (player == null) return 0;
            IKnowledgeProvider provider = Util.getKnowledgeProvider(player);
            if (provider == null) return 0;

            ItemInfo item = ItemInfo.fromStack(itemKey.toStack());
            if (!provider.getKnowledge().contains(item) || !itemKey.matches(item.createStack())) return 0;
            return extractEmc(player, provider, item,
                    Math.min(amount, Config.transmutationInterfaceAe2ItemCount.get()), mode.isSimulate());
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            ServerPlayer player = getOnlineOwner();
            if (player == null) return;
            IKnowledgeProvider provider = Util.getKnowledgeProvider(player);
            if (provider == null) return;

            BigInteger balance = provider.getEmc();
            if (balance.signum() <= 0) return;
            long limit = Config.transmutationInterfaceAe2ItemCount.get();
            for (ItemInfo item : provider.getKnowledge()) {
                long count = getAvailableCount(balance, IEMCProxy.INSTANCE.getValue(item), limit);
                if (count == 0) continue;
                AEItemKey key = AEItemKey.of(item.createStack());
                if (key != null) out.add(key, count);
            }
        }

        @Override
        public Component getDescription() {
            return getBlockState().getBlock().getName();
        }
    }

    @Nonnull
    @Override
    public <T> LazyOptional<T> getCapability(@Nonnull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) return itemHandlerCapability.cast();
        if (!isRemoved() && ModList.get().isLoaded("ae2") && Ae2Storage.matchesCapability(cap)) {
            if (ae2StorageCapability == null) ae2StorageCapability = Ae2Storage.createCapability(this);
            return ae2StorageCapability.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemHandlerCapability.invalidate();
        if (ae2StorageCapability != null) ae2StorageCapability.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        itemHandlerCapability = LazyOptional.of(ItemHandler::new);
        ae2StorageCapability = null;
    }
}
