package com.scryhat.equipment.client;

import com.scryhat.equipment.ArtificerMenu;
import com.scryhat.equipment.EquipmentState;
import com.scryhat.equipment.Stone;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class ArtificerScreen extends AbstractContainerScreen<ArtificerMenu> {
    private static final String[] TIERS = {"", "I", "II", "III", "IV", "V"};
    private Button apply;
    private int pending;
    private int uses;
    private int feedback;

    public ArtificerScreen(ArtificerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 188);
    }

    private static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int w, int h) {
        var texture = Identifier.fromNamespaceAndPath("scryhat_equipment", "textures/gui/artificer/" + name + ".png");
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, w, h, w, h);
    }

    @Override protected void init() {
        super.init();
        apply = addRenderableWidget(new Button(leftPos + 86, topPos + 75, 78, 15, Component.literal("Apply"), b -> {
            if (menu.ready() && pending != menu.token() && menu.getCarried().isEmpty()) {
                pending = menu.token();
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, pending);
            }
        }, narration -> narration.get()) {
            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partial) {
                sprite(g, !active ? "disabled" : isHoveredOrFocused() ? "hover" : "apply", getX(), getY(), 78, 15);
                g.centeredText(font, getMessage(), getX() + 39, getY() + 4, active ? 0xfffaf9f0 : 0xffa49cb8);
            }
        });
        apply.active = false;
    }

    @Override protected void containerTick() {
        super.containerTick();
        if (feedback > 0) feedback--;
        if (uses != menu.uses()) {
            uses = menu.uses();
            feedback = 35;
        }
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        super.extractBackground(g, mx, my, partial);
        sprite(g, "table", leftPos, topPos, imageWidth, imageHeight);
    }

    @Override public void extractContents(GuiGraphicsExtractor g, int mx, int my, float partial) {
        apply.active = menu.ready() && pending != menu.token() && menu.getCarried().isEmpty()
                && !menu.gear().isEmpty() && menu.stone() != null;
        super.extractContents(g, mx, my, partial);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) {
        g.centeredText(font, title, 88, 8, 0xffffde94);
        if (feedback > 0) g.text(font, "Applied", 168 - font.width("Applied"), 96, 0xffaff2bd, false);
        Stone stone = menu.stone();
        if (menu.gear().isEmpty() || stone == null) {
            if (menu.gear().isEmpty()) sprite(g, "gear", 36, 49, 16, 16);
            if (stone == null) sprite(g, "stone", 90, 27, 16, 16);
            fit(g, menu.gear().isEmpty() ? "Place gear" : "Place currency", 125, 54, 79, 0xff8aeadc);
            return;
        }
        g.text(font, stone.levels() + " lvl", 117, 31, 0xffaff2bd, false);
        if (!menu.ready()) {
            var lines = font.split(Component.literal(menu.reason()), 80);
            int top = 59 - lines.size() * 5;
            for (var line : lines) {
                g.text(font, line, 125 - font.width(line) / 2, top, 0xffffb799, false);
                top += 10;
            }
            return;
        }
        var state = EquipmentState.read(menu.gear()).result().flatMap(s -> s).orElse(null);
        if (stone.tier > 0) {
            g.centeredText(font, "Tier " + TIERS[state == null ? 1 : state.tier()] + " → " + TIERS[stone.tier],
                    125, menu.affected() == 0 ? 54 : 49, 0xff8aeadc);
            if (menu.affected() != 0) {
                String label = switch (menu.affected()) {
                    case 1 -> "Durability";
                    case 2 -> "Implicit";
                    default -> "Durability · Implicit";
                };
                fit(g, label, 125, 60, 79, 0xfff0e9ff);
            }
            return;
        }
        if (stone == Stone.JEWELLERS) {
            fit(g, "Capacity " + menu.affected() + " → " + (menu.affected() + 1), 125, 54, 79, 0xff8aeadc);
            return;
        }
        boolean removal = stone == Stone.ANNULMENT || stone == Stone.SCOURING;
        var lines = new ArrayList<String>();
        if (stone == Stone.TRANSMUTATION || stone == Stone.REGAL) lines.add("+ Attribute");
        else if (state != null && stone == Stone.BLESSED) {
            state.activeImplicit().ifPresent(r -> lines.add(EquipmentDisplay.statLine(r, false)));
        } else if (state != null) {
            for (int i = 0; i < state.explicit().size(); i++) {
                if ((menu.affected() & (1 << i)) != 0) lines.add(EquipmentDisplay.statLine(state.explicit().get(i), stone == Stone.ELEVATION));
            }
        }
        int width = Math.min(60, lines.stream().mapToInt(font::width).max().orElse(0));
        sprite(g, removal ? "trash" : "die", 125 - (width + 19) / 2, 51, 16, 16);
        int y = 59 - 5 * lines.size();
        for (String line : lines) {
            fit(g, line, 135, y, 60, 0xffb7eada);
            y += 10;
        }
    }

    private void fit(GuiGraphicsExtractor g, String text, int center, int y, int width, int color) {
        float scale = Math.min(1f, (float) width / font.width(text));
        g.pose().pushMatrix();
        g.pose().translate(center, y + (1 - scale) * 4);
        g.pose().scale(scale, scale);
        g.centeredText(font, text, 0, 0, color);
        g.pose().popMatrix();
    }

    private List<Component> effect(ItemStack item, Stone stone) {
        var lines = new ArrayList<Component>();
        lines.add(item.getHoverName());
        lines.add(Component.literal(stone.effect).withStyle(ChatFormatting.AQUA));
        lines.add(Component.literal(stone.isOrb() ? "One orb consumed on use" : "One stone consumed on use").withStyle(ChatFormatting.GRAY));
        if (item == menu.getSlot(1).getItem() && !menu.ready()) lines.add(Component.literal(menu.reason()).withStyle(ChatFormatting.RED));
        return lines;
    }

    @Override protected void extractTooltip(GuiGraphicsExtractor g, int mx, int my) {
        var item = apply.isHovered() ? menu.currency() : hoveredSlot == null ? ItemStack.EMPTY : hoveredSlot.getItem();
        var stone = Stone.of(item);
        if (!menu.getCarried().isEmpty() || stone == null && !apply.isHovered()) {
            super.extractTooltip(g, mx, my);
            return;
        }
        var lines = stone == null ? List.<Component>of(Component.literal(menu.reason())) : effect(item, stone);
        int limit = Math.min(160, width / 2 - 18);
        g.setTooltipForNextFrame(lines.stream().flatMap(line -> font.split(line, limit).stream()).toList(), mx, my);
    }
}
