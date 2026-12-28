package com.scryhat.equipment.client;

import com.scryhat.equipment.GildingMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

public final class GildingScreen extends AbstractContainerScreen<GildingMenu> {
    private static final String KEY = "gui.scryhat_equipment.gilding.";
    private Button hammer;
    private int pending;

    public GildingScreen(GildingMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 192, 178);
    }

    private static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int width, int height) {
        var texture = Identifier.parse("scryhat_equipment:textures/gui/gilding/" + name + ".png");
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, width, height, width, height);
    }

    private boolean eligible() {
        return menu.ready() && pending != menu.token() && menu.getCarried().isEmpty()
                && !menu.gear().isEmpty() && !menu.currency().isEmpty();
    }

    @Override protected void init() {
        super.init();
        hammer = addRenderableWidget(new Button(leftPos + 85, topPos + 45, 23, 23,
                Component.translatable(KEY + "strike"), button -> {
            if (!eligible()) return;
            pending = menu.token();
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, pending);
        }, narration -> narration.get().append(". ").append(Component.translatable(KEY + "warning"))) {
            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partial) {
                sprite(g, !eligible() ? "disabled" : isHoveredOrFocused() ? "hover" : "mallet", getX(), getY(), 23, 23);
            }
        });
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        super.extractBackground(g, mx, my, partial);
        sprite(g, "iron", leftPos, topPos, imageWidth, imageHeight);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) {
        if (menu.gear().isEmpty()) sprite(g, "gear", 76, 25, 16, 16);
        if (menu.currency().isEmpty()) sprite(g, "bar", 105, 25, 16, 16);
        g.centeredText(font, menu.outcome().isEmpty() ? title.getString() : menu.outcome(), 96, 8, 0xffffcf73);
        g.centeredText(font, "5 levels · Permanent lock", 96, 73, 0xffffce89);
    }

    @Override protected void extractTooltip(GuiGraphicsExtractor g, int mx, int my) {
        if (!hammer.isHovered() && (!hammer.isFocused() || hoveredSlot != null)) {
            super.extractTooltip(g, mx, my);
            return;
        }
        var lines = new ArrayList<FormattedCharSequence>();
        int limit = Math.min(192, width / 2 - 16);
        for (String key : List.of("strike", "cost", "gain", "loss")) {
            lines.addAll(font.split(Component.translatable(KEY + key)
                    .withStyle(key.equals("strike") ? ChatFormatting.YELLOW : ChatFormatting.WHITE), limit));
        }
        if (!menu.ready()) lines.addAll(font.split(Component.literal(menu.reason()).withStyle(ChatFormatting.RED), limit));
        lines.addAll(font.split(Component.translatable(KEY + "warning").withStyle(ChatFormatting.GOLD), limit));
        g.setTooltipForNextFrame(lines, hammer.isHovered() ? mx : hammer.getX() + 23, hammer.isHovered() ? my : hammer.getY());
    }
}
