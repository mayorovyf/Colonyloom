package colonyloom.minecraft.life.client;

import colonyloom.minecraft.life.LifeText;
import colonyloom.minecraft.life.net.LifePayloads;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class CitizenScreen extends Screen {
    static final int teen_pro_YT_WIDTH = 340;
    static final int teen_pro_YT_HEIGHT = 216;
    static final int teen_pro_YT_SIDE = 84;
    static final int teen_pro_YT_LINE = 14;
    static final int teen_pro_YT_BAR = 86;
    static final int teen_pro_YT_HEALTH_TAB = 2;

    private record Row(FormattedCharSequence label, FormattedCharSequence value, int bar) {}

    private final LifePayloads.Card teen_pro_YT_card;
    private final Screen teen_pro_YT_back;
    private final List<Row> teen_pro_YT_rows = new ArrayList<>();
    private int teen_pro_YT_tab, teen_pro_YT_offset;
    private int teen_pro_YT_left, teen_pro_YT_top, teen_pro_YT_panelWidth, teen_pro_YT_panelHeight;

    public CitizenScreen(LifePayloads.Card card, Screen back) {
        super(Component.literal(card.name()));
        teen_pro_YT_card = card;
        teen_pro_YT_back = back;
    }

    Screen back() { return teen_pro_YT_back; }

    @Override
    protected void init() {
        teen_pro_YT_panelWidth = Math.min(teen_pro_YT_WIDTH, width - 16);
        teen_pro_YT_panelHeight = Math.min(teen_pro_YT_HEIGHT, height - 16);
        teen_pro_YT_left = (width - teen_pro_YT_panelWidth) / 2;
        teen_pro_YT_top = (height - teen_pro_YT_panelHeight) / 2;
        rebuild();
    }

    private void rebuild() {
        clearWidgets();
        layout();
        List<LifePayloads.Tab> tabs = teen_pro_YT_card.tabs();
        int y = teen_pro_YT_top + 104;
        for (int i = 0; i < tabs.size(); i++) {
            int tab = i;
            Button button = addRenderableWidget(Button.builder(LifeText.any(tabs.get(i).title()), ignored -> {
                teen_pro_YT_tab = tab;
                teen_pro_YT_offset = 0;
                rebuild();
            }).bounds(teen_pro_YT_left + 6, y + i * 17, teen_pro_YT_SIDE - 8, 16).build());
            button.active = teen_pro_YT_tab != i;
        }
        int footer = teen_pro_YT_top + teen_pro_YT_panelHeight - 24;
        int right = teen_pro_YT_left + teen_pro_YT_panelWidth - 6;
        addRenderableWidget(Button.builder(Component.translatable("screen.colonyloom.life.close"), ignored -> onClose()).bounds(right - 70, footer, 70, 18).build());
        if (teen_pro_YT_back != null) addRenderableWidget(Button.builder(Component.translatable("screen.colonyloom.card.back"), ignored -> back(true))
                .bounds(right - 144, footer, 70, 18).build());
        if (teen_pro_YT_card.inventory() && teen_pro_YT_card.entityId() >= 0) {
            addRenderableWidget(Button.builder(Component.translatable("screen.colonyloom.card.inventory"), ignored ->
                    LifeClient.action(LifePayloads.Action.teen_pro_YT_INVENTORY, teen_pro_YT_card.entityId(), null))
                    .bounds(teen_pro_YT_left + teen_pro_YT_SIDE + 4, footer, 80, 18).build());
        }
    }

    private void back(boolean button) {
        if (minecraft != null) minecraft.setScreen(button ? teen_pro_YT_back : null);
    }

    private List<LifePayloads.Line> lines() {
        List<LifePayloads.Tab> tabs = teen_pro_YT_card.tabs();
        return tabs.isEmpty() ? List.of() : tabs.get(Math.max(0, Math.min(tabs.size() - 1, teen_pro_YT_tab))).lines();
    }

    private void layout() {
        teen_pro_YT_rows.clear();
        int available = Math.max(40, teen_pro_YT_panelWidth - teen_pro_YT_SIDE - 14);
        for (LifePayloads.Line line : lines()) {
            Component label = LifeText.any(line.label());
            Component value = line.value().isEmpty() ? null : LifeText.any(line.value());
            int reserved = line.bar() >= 0 ? teen_pro_YT_BAR + 4 : 0;
            if (value == null ? font.width(label) + reserved <= available : font.width(label) + 8 + font.width(value) + reserved <= available) {
                teen_pro_YT_rows.add(new Row(label.getVisualOrderText(), value == null ? null : value.getVisualOrderText(), line.bar()));
                continue;
            }
            List<FormattedCharSequence> head = font.split(label, Math.max(40, available - reserved));
            for (int i = 0; i < head.size(); i++) teen_pro_YT_rows.add(new Row(head.get(i), null, i == 0 ? line.bar() : -1));
            if (value != null) for (FormattedCharSequence part : font.split(value, available - 8)) teen_pro_YT_rows.add(new Row(null, part, -1));
        }
    }

    private int visible() {
        return Math.max(1, (teen_pro_YT_panelHeight - 30 - 34) / teen_pro_YT_LINE);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        int left = teen_pro_YT_left, top = teen_pro_YT_top, w = teen_pro_YT_panelWidth, h = teen_pro_YT_panelHeight;
        graphics.fill(left, top, left + w, top + h, BuildingScreen.teen_pro_YT_COVER);
        graphics.renderOutline(left, top, w, h, BuildingScreen.teen_pro_YT_COVER_EDGE);
        graphics.fill(left + 3, top + 3, left + w - 3, top + h - 3, BuildingScreen.teen_pro_YT_PAGE);
        graphics.fill(left + 3, top + h - 5, left + w - 3, top + h - 3, BuildingScreen.teen_pro_YT_PAGE_SHADE);
        graphics.fill(left + 5, top + 5, left + teen_pro_YT_SIDE, top + 100, 0xff242424);
        graphics.renderOutline(left + 5, top + 5, teen_pro_YT_SIDE - 5, 95, BuildingScreen.teen_pro_YT_RULE);
        Entity entity = minecraft == null || minecraft.level == null || teen_pro_YT_card.entityId() < 0 ? null : minecraft.level.getEntity(teen_pro_YT_card.entityId());
        if (entity instanceof LivingEntity living) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, left + 6, top + 6, left + teen_pro_YT_SIDE - 2, top + 98, 32, 0.0625F, mouseX, mouseY, living);
        } else {
            graphics.drawCenteredString(font, Component.translatable("screen.colonyloom.card.far"), left + teen_pro_YT_SIDE / 2 + 2, top + 48, 0xffffff);
        }
        int content = left + teen_pro_YT_SIDE + 6;
        int contentRight = left + w - 8;
        graphics.drawString(font, Component.literal(teen_pro_YT_card.name()), content, top + 9, BuildingScreen.teen_pro_YT_TITLE, false);
        graphics.drawString(font, LifeText.any(teen_pro_YT_card.subtitle()), content, top + 20, BuildingScreen.teen_pro_YT_FAINT, false);
        graphics.fill(content, top + 31, contentRight, top + 32, BuildingScreen.teen_pro_YT_RULE);
        int capacity = visible();
        int total = teen_pro_YT_rows.size();
        teen_pro_YT_offset = Math.max(0, Math.min(teen_pro_YT_offset, Math.max(0, total - capacity)));
        int y = top + 36;
        graphics.enableScissor(content, top + 34, contentRight, top + h - 28);
        for (int i = teen_pro_YT_offset; i < Math.min(total, teen_pro_YT_offset + capacity); i++) {
            Row row = teen_pro_YT_rows.get(i);
            if (row.label() != null) graphics.drawString(font, row.label(), content, y + 2, BuildingScreen.teen_pro_YT_INK, false);
            int valueRight = contentRight;
            if (row.bar() >= 0) {
                int barLeft = contentRight - teen_pro_YT_BAR;
                graphics.fill(barLeft, y + 2, contentRight, y + 10, 0xff999999);
                graphics.fill(barLeft, y + 2, barLeft + teen_pro_YT_BAR * Math.min(100, row.bar()) / 100, y + 10, color(row.bar()));
                valueRight = barLeft - 4;
            }
            if (row.value() != null) graphics.drawString(font, row.value(), row.label() == null ? content + 8 : valueRight - font.width(row.value()), y + 2, BuildingScreen.teen_pro_YT_VALUE, false);
            y += teen_pro_YT_LINE;
        }
        graphics.disableScissor();
        if (total > capacity) {
            String more = (teen_pro_YT_offset + 1) + "-" + Math.min(total, teen_pro_YT_offset + capacity) + " / " + total;
            graphics.drawString(font, more, contentRight - font.width(more), top + 9, BuildingScreen.teen_pro_YT_FAINT, false);
        }
        for (var child : children()) if (child instanceof Renderable widget) widget.render(graphics, mouseX, mouseY, partialTick);
    }

    private int color(int bar) {
        if (teen_pro_YT_tab == teen_pro_YT_HEALTH_TAB) return 0xFFA9382E;
        int red = bar < 50 ? 0xB0 : 0xB0 - (bar - 50) * 2;
        int green = bar < 50 ? 0x48 + bar * 2 : 0x98;
        return 0xFF000000 | Math.max(0, Math.min(255, red)) << 16 | Math.max(0, Math.min(255, green)) << 8 | 0x30;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        teen_pro_YT_offset = Math.max(0, Math.min(Math.max(0, teen_pro_YT_rows.size() - visible()), teen_pro_YT_offset + (scrollY < 0 ? 1 : -1)));
        return true;
    }

    @Override
    public void onClose() {
        back(false);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
