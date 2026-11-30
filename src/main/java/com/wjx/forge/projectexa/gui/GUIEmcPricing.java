package com.wjx.forge.projectexa.gui;

import com.wjx.forge.projectexa.Main;
import com.wjx.forge.projectexa.gui.container.ContainerEmcPricing;
import com.wjx.forge.projectexa.gui.container.ContainerEmcPricing.Change;
import com.wjx.forge.projectexa.integrations.jei.JeiPlugin;
import com.wjx.forge.projectexa.net.PacketHandler;
import com.wjx.forge.projectexa.net.packets.to_server.PacketEmcPricingAction;
import moze_intel.projecte.api.proxy.IEMCProxy;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

@Mod.EventBusSubscriber(modid = Main.MOD_ID, value = Dist.CLIENT)
public final class GUIEmcPricing extends AbstractContainerScreen<ContainerEmcPricing> {
    private static final int SIDE_WIDTH = 108;
    private static final int SIDE_GAP = 4;
    private static final int ROW_START = 23;
    private static final int ROW_HEIGHT = 19;
    private static final int ROW_PADDING = 7;
    private static final int CANCEL_SIZE = 14;
    private static final int TARGET_X = 8;
    private static final int TARGET_Y = 24;
    private static final int TEXT_COLOR = 0x404040;
    private static final int SLOT_COLOR = 0xFF8B8B8B;

    private final NumberFormat numbers = NumberFormat.getIntegerInstance(Locale.ROOT);
    private final Button[] cancelButtons = new Button[ContainerEmcPricing.PAGE_SIZE];
    private ItemStack target = ItemStack.EMPTY;
    private EditBox priceBox;
    private Button record;
    private Button recordAndReload;
    private Button previousPage;
    private Button nextPage;
    private boolean pickingWithMouse;

    public GUIEmcPricing(ContainerEmcPricing menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 214;
        inventoryLabelY = ContainerEmcPricing.INVENTORY_Y - 12;
    }

    @Override
    protected void init() {
        String input = priceBox == null ? "" : priceBox.getValue();
        super.init();
        // Center the editor on wide windows and keep the left panel visible at large GUI scales.
        leftPos = Math.min(Math.max(leftPos, SIDE_WIDTH + SIDE_GAP), Math.max(leftPos, width - imageWidth));

        priceBox = addRenderableWidget(new EditBox(font, leftPos + 52, topPos + 61, 107, 16, text("new_price")));
        priceBox.setMaxLength(64);
        priceBox.setFilter(value -> value.chars().allMatch(character -> character >= '0' && character <= '9'));
        priceBox.setValue(input);
        priceBox.setResponder(value -> updateButtons());
        record = addRenderableWidget(Button.builder(text("record"), button -> submit(false))
                .bounds(leftPos + 7, topPos + 94, 72, 20).build());
        recordAndReload = addRenderableWidget(Button.builder(text("record_and_reload"), button -> submit(true))
                .bounds(leftPos + 81, topPos + 94, 88, 20).build());
        previousPage = addRenderableWidget(Button.builder(Component.literal("<"), button -> turnPage(-1))
                .bounds(sideLeft() + 7, topPos + 160, 19, 18).build());
        nextPage = addRenderableWidget(Button.builder(Component.literal(">"), button -> turnPage(1))
                .bounds(sideLeft() + SIDE_WIDTH - 26, topPos + 160, 19, 18).build());
        addRenderableWidget(Button.builder(text("reload"), button ->
                        PacketHandler.sendToServer(PacketEmcPricingAction.reload(menu.containerId)))
                .bounds(sideLeft() + 7, topPos + imageHeight - 27, SIDE_WIDTH - 14, 20).build());
        for (int row = 0; row < cancelButtons.length; row++) {
            int index = row;
            cancelButtons[row] = addRenderableWidget(Button.builder(Component.literal("×"), button -> cancelChange(index))
                    .bounds(sideLeft() + SIDE_WIDTH - ROW_PADDING - CANCEL_SIZE - 2,
                            changeRowY(row) + 2, CANCEL_SIZE, CANCEL_SIZE)
                    .tooltip(Tooltip.create(text("cancel"))).build());
        }
        updateButtons();
        requestPage(menu.page());
    }

    public Rect2i getChangesArea() {
        return new Rect2i(sideLeft(), topPos, SIDE_WIDTH, imageHeight);
    }

    private int sideLeft() {
        return leftPos - SIDE_WIDTH - SIDE_GAP;
    }

    public void selectFromJei(ItemStack stack) {
        pickingWithMouse = true;
        selectItem(stack);
    }

    private void selectItem(ItemStack stack) {
        if (!stack.isEmpty()) {
            long price = IEMCProxy.INSTANCE.getValue(stack);
            selectItem(stack, price > 0 ? Long.toString(price) : "");
        }
    }

    private void selectItem(ItemStack stack, String price) {
        target = stack.copyWithCount(1);
        priceBox.setValue(price);
        setFocused(priceBox);
        priceBox.setCursorPosition(0);
        priceBox.setHighlightPos(priceBox.getValue().length());
        updateButtons();
    }

    private void submit(boolean reload) {
        long price = parsedPrice();
        if (!target.isEmpty() && price >= 0) {
            PacketHandler.sendToServer(PacketEmcPricingAction.record(menu.containerId, target, price, reload));
            setFocused(null);
        }
    }

    private long parsedPrice() {
        try {
            return Long.parseLong(priceBox.getValue());
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private void cancelChange(int index) {
        if (index < menu.changes().size()) {
            Change change = menu.changes().get(index);
            PacketHandler.sendToServer(PacketEmcPricingAction.cancel(menu.containerId, change.item(), change.newPrice()));
        }
    }

    private void updateButtons() {
        boolean valid = !target.isEmpty() && parsedPrice() >= 0;
        record.active = valid;
        recordAndReload.active = valid;
        previousPage.active = menu.page() > 0;
        nextPage.active = menu.page() < ContainerEmcPricing.lastPage(menu.total());
        for (int i = 0; i < cancelButtons.length; i++) {
            cancelButtons[i].visible = i < menu.changes().size();
        }
    }

    private void requestPage(int page) {
        PacketHandler.sendToServer(PacketEmcPricingAction.page(menu.containerId, page));
    }

    private boolean turnPage(int direction) {
        int page = menu.page() + direction;
        if (page < 0 || page > ContainerEmcPricing.lastPage(menu.total())) {
            return false;
        }
        requestPage(page);
        return true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        updateButtons();
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);

        if (isHovering(TARGET_X, TARGET_Y, 16, 16, mouseX, mouseY) && menu.getCarried().isEmpty()) {
            if (target.isEmpty()) {
                graphics.renderTooltip(font, text("choose"), mouseX, mouseY);
            } else {
                graphics.renderTooltip(font, target, mouseX, mouseY);
            }
        }
        int row = changeRowAt(mouseX, mouseY);
        if (row >= 0 && !cancelButtons[row].isMouseOver(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            Change change = menu.changes().get(row);
            graphics.renderComponentTooltip(font, List.of(change.item().getHoverName(),
                    text("current", priceLabel(change.oldPrice())), text("new_price_value", priceLabel(change.newPrice()))),
                    mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        drawInset(graphics, leftPos, topPos, imageWidth, imageHeight, 0xFFC6C6C6, 0xFFFFFFFF, 0xFF373737);
        drawInset(graphics, sideLeft(), topPos, SIDE_WIDTH, imageHeight, 0xFFC6C6C6, 0xFFFFFFFF, 0xFF373737);
        drawSlot(graphics, leftPos + TARGET_X, topPos + TARGET_Y);
        for (Slot slot : menu.slots) {
            drawSlot(graphics, leftPos + slot.x, topPos + slot.y);
        }

        graphics.drawString(font, fit(text("pending", menu.total()), SIDE_WIDTH - 14),
                sideLeft() + 7, topPos + 8, TEXT_COLOR, false);
        for (int i = 0; i < menu.changes().size(); i++) {
            Change change = menu.changes().get(i);
            int x = sideLeft() + ROW_PADDING;
            int y = changeRowY(i);
            graphics.fill(x, y, x + SIDE_WIDTH - 2 * ROW_PADDING, y + ROW_HEIGHT - 1,
                    i == changeRowAt(mouseX, mouseY) ? 0xFFE5E5E5 : 0xFFB5B5B5);
            graphics.renderItem(change.item(), x + 1, y + 1);
            int textX = x + 20;
            int textWidth = cancelButtons[i].getX() - textX - 2;
            graphics.drawString(font, fit(change.item().getHoverName(), textWidth), textX, y + 1, TEXT_COLOR, false);
            Component prices = Component.literal(priceLabel(change.oldPrice()) + " → " + priceLabel(change.newPrice()));
            graphics.drawString(font, fit(prices, textWidth), textX, y + 9, TEXT_COLOR, false);
        }
        if (menu.total() == 0) {
            graphics.drawString(font, fit(text("empty"), SIDE_WIDTH - 14),
                    sideLeft() + 7, topPos + ROW_START, TEXT_COLOR, false);
        }
        String page = (menu.page() + 1) + " / " + (ContainerEmcPricing.lastPage(menu.total()) + 1);
        graphics.drawString(font, page, sideLeft() + (SIDE_WIDTH - font.width(page)) / 2,
                topPos + 165, TEXT_COLOR, false);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        if (target.isEmpty()) {
            graphics.drawString(font, fit(text("choose"), 137), 30, 28, TEXT_COLOR, false);
        } else {
            graphics.renderItem(target, TARGET_X, TARGET_Y);
            graphics.drawString(font, fit(target.getHoverName(), 137), 30, 23, TEXT_COLOR, false);
            Component id = Component.literal(BuiltInRegistries.ITEM.getKey(target.getItem()).toString());
            graphics.drawString(font, fit(id, 137), 30, 34, TEXT_COLOR, false);
        }

        Component current = text("current", target.isEmpty() ? "—" : priceLabel(IEMCProxy.INSTANCE.getValue(target)));
        graphics.drawString(font, fit(current, 160), 8, 48, TEXT_COLOR, false);
        graphics.drawString(font, fit(text("new_price"), 41), 8, 65, TEXT_COLOR, false);
        Component status = menu.status();
        if (!priceBox.getValue().isEmpty() && parsedPrice() < 0) {
            status = text("invalid").withStyle(ChatFormatting.DARK_RED);
        } else if (!target.isEmpty() && parsedPrice() == 0 && priceBox.isFocused()) {
            status = text("disable_hint");
        }
        graphics.drawString(font, fit(status, 160), 8, 81, TEXT_COLOR, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            pickingWithMouse = false;
            if (isHovering(TARGET_X, TARGET_Y, 16, 16, mouseX, mouseY)) {
                pickingWithMouse = true;
                selectItem(menu.getCarried());
                return true;
            }
            int row = changeRowAt(mouseX, mouseY);
            if (row >= 0) {
                pickingWithMouse = true;
                if (!cancelButtons[row].mouseClicked(mouseX, mouseY, button)) {
                    Change change = menu.changes().get(row);
                    selectItem(change.item(), Long.toString(change.newPrice()));
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        // This press never reached the container, so it has no inventory click to finish.
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && pickingWithMouse) {
            pickingWithMouse = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        return !inChangesPanel(mouseX, mouseY) && super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (inChangesPanel(mouseX, mouseY)) {
            return delta != 0 && turnPage(delta < 0 ? 1 : -1);
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private boolean inChangesPanel(double mouseX, double mouseY) {
        return mouseX >= sideLeft() && mouseX < sideLeft() + SIDE_WIDTH
                && mouseY >= topPos && mouseY < topPos + imageHeight;
    }

    private int changeRowAt(double mouseX, double mouseY) {
        double y = mouseY - changeRowY(0);
        int index = (int) (y / ROW_HEIGHT);
        return inChangesPanel(mouseX, mouseY) && y >= 0 && index < menu.changes().size() ? index : -1;
    }

    private int changeRowY(int row) {
        return topPos + ROW_START + row * ROW_HEIGHT;
    }

    private FormattedCharSequence fit(Component text, int width) {
        if (font.width(text) <= width) {
            return text.getVisualOrderText();
        }
        return Component.literal(font.plainSubstrByWidth(text.getString(), width - font.width("…")) + "…")
                .withStyle(text.getStyle()).getVisualOrderText();
    }

    private String priceLabel(long price) {
        return numbers.format(price);
    }

    private static void drawSlot(GuiGraphics graphics, int x, int y) {
        drawInset(graphics, x - 1, y - 1, 18, 18, SLOT_COLOR, 0xFF373737, 0xFFFFFFFF);
    }

    private static void drawInset(GuiGraphics graphics, int x, int y, int width, int height,
                                  int fill, int top, int bottom) {
        graphics.fill(x, y, x + width, y + height, fill);
        graphics.hLine(x, x + width - 2, y, top);
        graphics.vLine(x, y, y + height - 1, top);
        graphics.hLine(x + 1, x + width - 1, y + height - 1, bottom);
        graphics.vLine(x + width - 1, y, y + height - 1, bottom);
    }

    private static MutableComponent text(String key, Object... arguments) {
        return Component.translatable("gui.projectexa.emc_pricing." + key, arguments);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pickFromJei(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT && event.getScreen() instanceof GUIEmcPricing screen
                && ModList.get().isLoaded("jei") && JeiPlugin.selectPricingItem(screen)) {
            event.setCanceled(true);
        }
    }
}
