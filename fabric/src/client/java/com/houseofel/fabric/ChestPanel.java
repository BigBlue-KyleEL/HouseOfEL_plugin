package com.houseofel.fabric;

import com.houseofel.common.net.ChestPanelPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A small House of EL panel beside an open chest window: a job's material checklist sent by
 * the server ({@link ChestPanelPayload}) — [checkbox] [icon] in chest / needed per row
 * (Kyle, 2026-10-11). Drawn after the chest window each frame, in the House of EL frame
 * (nine-sliced, so the corners stay crisp at this small size); gone when the chest closes.
 */
final class ChestPanel {

    private static final Identifier FRAME = Identifier.fromNamespaceAndPath("houseofel", "textures/gui/panel_main.png");
    private static final int TEX_W = 1570;
    private static final int TEX_H = 922;
    /** Frame thickness in the texture, and drawn on screen. */
    private static final int SRC_EDGE = 85;
    private static final int EDGE = 9;
    private static final int PAD = 10;
    private static final int ROW_H = 18;
    private static final int CHEST_W = 176;
    private static final int LINE_H = 10;
    /** Space between the panel and the chest window, and to the edge of the screen. */
    private static final int GAP = 4;
    private static final int MARGIN = 2;

    private static volatile ChestPanelPayload current;
    private static Screen bound;
    private static final Map<String, ItemStack> icons = new HashMap<>();

    private ChestPanel() {}

    static void receive(ChestPanelPayload payload) {
        if (!payload.open()) {
            current = null;
            bound = null;
        } else {
            current = payload;
        }
    }

    /** A chest window opened: the checklist the server sent for it belongs to this window. */
    static void attach(Screen screen) {
        if (current != null) bound = screen;
    }

    static void detach(Screen screen) {
        if (screen == bound) {
            bound = null;
            current = null;
        }
    }

    static void render(ContainerScreen screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
        ChestPanelPayload panel = current;
        if (panel == null) return;
        if (bound == null) bound = screen; // the panel arrived just after the window opened
        if (bound != screen) return;
        Font font = Minecraft.getInstance().font;

        int rowW = 0;
        for (ChestPanelPayload.Row row : panel.rows()) rowW = Math.max(rowW, 34 + font.width(count(row)));
        int chestH = 114 + screen.getMenu().getRowCount() * 18;
        int chestLeft = (screen.width - CHEST_W) / 2;
        int chestTop = (screen.height - chestH) / 2;

        // The panel only gets the room beside the chest window: a long title wraps, and where even
        // the rows are too wide or too many (small windows, big GUI scale) the whole panel shrinks.
        int room = Math.max(1, chestLeft - GAP - MARGIN);
        int most = Math.max(rowW, room - PAD * 2);
        // "Walter's build (+10 more)" breaks before the bracket, not inside it.
        String text = font.width(panel.title()) <= most ? panel.title() : panel.title().replace(" (+", "\n(+");
        List<FormattedCharSequence> title = font.split(Component.literal(text), most);
        int inner = rowW;
        for (FormattedCharSequence line : title) inner = Math.max(inner, font.width(line));
        int titleH = title.size() * LINE_H + 2;
        int w = inner + PAD * 2;
        int h = PAD + titleH + panel.rows().size() * ROW_H + PAD - 4;
        float scale = Math.min(1f, Math.min(room / (float) w, (screen.height - MARGIN * 2) / (float) h));
        float x = chestLeft - GAP - w * scale;
        float y = Math.max(MARGIN, Math.min(chestTop, screen.height - MARGIN - h * scale));

        String hovered = null;
        float mx = (mouseX - x) / scale;
        float my = (mouseY - y) / scale;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        frame(g, 0, 0, w, h);
        for (int i = 0; i < title.size(); i++) g.text(font, title.get(i), PAD, PAD + i * LINE_H, 0xFFE0B860, true);
        int ry = PAD + titleH;
        for (ChestPanelPayload.Row row : panel.rows()) {
            int cx = PAD;
            int cy = ry + 4;
            // Checkbox: a framed square, ticked green once the chest has enough.
            g.fill(cx, cy, cx + 10, cy + 10, 0xFF8B6B3D);
            g.fill(cx + 1, cy + 1, cx + 9, cy + 9, 0xFF1A1410);
            if (row.done()) g.text(font, "✔", cx + 1, cy + 1, 0xFF5BD35B, false);
            g.item(icon(row.itemId()), cx + 14, ry + 1);
            int colour = row.done() ? 0xFF8EE08E : 0xFFE8E0D0;
            g.text(font, count(row), cx + 34, ry + 5, colour, true);
            if (mx >= 0 && mx < w && my >= ry && my < ry + ROW_H) hovered = row.label();
            ry += ROW_H;
        }
        g.pose().popMatrix();

        // Drawn right here: the screen's own tooltips are already done by now, so one that is
        // only asked for ("setTooltipForNextFrame") would never show.
        if (hovered != null) {
            g.nextStratum();
            g.tooltip(font, List.of(ClientTooltipComponent.create(Component.literal(hovered).getVisualOrderText())),
                    mouseX, mouseY, DefaultTooltipPositioner.INSTANCE, null, false);
        }
    }

    private static String count(ChestPanelPayload.Row row) {
        return row.have() + "/" + row.need();
    }

    private static ItemStack icon(String itemId) {
        return icons.computeIfAbsent(itemId, key -> {
            Identifier id = Identifier.tryParse(key);
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return ItemStack.EMPTY;
            return new ItemStack(BuiltInRegistries.ITEM.getValue(id));
        });
    }

    /** The House of EL frame, nine-sliced: corners at their size, edges and middle stretched. */
    private static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int s = SRC_EDGE;
        int e = EDGE;
        int midSW = TEX_W - 2 * s;
        int midSH = TEX_H - 2 * s;
        int midW = w - 2 * e;
        int midH = h - 2 * e;
        // corners
        part(g, x, y, e, e, 0, 0, s, s);
        part(g, x + w - e, y, e, e, TEX_W - s, 0, s, s);
        part(g, x, y + h - e, e, e, 0, TEX_H - s, s, s);
        part(g, x + w - e, y + h - e, e, e, TEX_W - s, TEX_H - s, s, s);
        // edges
        part(g, x + e, y, midW, e, s, 0, midSW, s);
        part(g, x + e, y + h - e, midW, e, s, TEX_H - s, midSW, s);
        part(g, x, y + e, e, midH, 0, s, s, midSH);
        part(g, x + w - e, y + e, e, midH, TEX_W - s, s, s, midSH);
        // middle
        part(g, x + e, y + e, midW, midH, s, s, midSW, midSH);
    }

    private static void part(GuiGraphicsExtractor g, int x, int y, int w, int h, int u, int v, int uw, int vh) {
        if (w <= 0 || h <= 0) return;
        g.blit(RenderPipelines.GUI_TEXTURED, FRAME, x, y, u, v, w, h, uw, vh, TEX_W, TEX_H);
    }
}
