package colonyloom.minecraft.life.client;

import colonyloom.minecraft.life.LifeText;
import colonyloom.minecraft.life.net.LifePayloads;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;

public final class BuildingScreen extends Screen {
    public static final String teen_pro_YT_TAB = "tab:";
    public static final String teen_pro_YT_CARD = "card:";
    static final int teen_pro_YT_WIDTH = 384;
    static final int teen_pro_YT_HEIGHT = 222;
    static final int teen_pro_YT_BUTTON = 136;
    static final int teen_pro_YT_STEP = 20;
    static final int teen_pro_YT_LINE = 11;
    static final int teen_pro_YT_BAR = 36;
    static final int teen_pro_YT_TAB_WIDTH = 64;
    static final int teen_pro_YT_TAB_STEP = 19;
    static final int teen_pro_YT_COVER = DeskScreen.DEEP;
    static final int teen_pro_YT_COVER_EDGE = 0xffb59462;
    static final int teen_pro_YT_PAGE = DeskScreen.PAPER;
    static final int teen_pro_YT_PAGE_SHADE = DeskScreen.SOFT;
    static final int teen_pro_YT_RULE = 0xffae9065;
    static final int teen_pro_YT_INK = DeskScreen.INK;
    static final int teen_pro_YT_VALUE = DeskScreen.GREEN;
    static final int teen_pro_YT_NOTICE = 0x8a2020;
    static final int teen_pro_YT_TITLE = 0x111111;
    static final int teen_pro_YT_FAINT = DeskScreen.BROWN;

    private record Row(FormattedCharSequence label, FormattedCharSequence value, int color, int bar) {}

    private final Atlas atlas=new Atlas();
    private int refreshTimer;
    @Override public void tick() {
        super.tick();
        if (!atlas.active() && teen_pro_YT_view.tab()==0 && !teen_pro_YT_view.lines().isEmpty()
                && teen_pro_YT_view.lines().getFirst().label().equals(colonyloom.core.life.RichText.key("screen.colonyloom.hall.pioneers"))
                && ++refreshTimer>=20) { refreshTimer=0; chosen("tab:0"); }
        if (atlas.active() && ++refreshTimer>=60) { refreshTimer=0; chosen(atlas.refresh()); }
    }
    private LifePayloads.Building teen_pro_YT_view;
    private final List<Row> teen_pro_YT_rows = new ArrayList<>();
    private int teen_pro_YT_left, teen_pro_YT_top, teen_pro_YT_panelWidth, teen_pro_YT_panelHeight;
    private int teen_pro_YT_textOffset, teen_pro_YT_choiceOffset;

    public BuildingScreen(LifePayloads.Building view) {
        super(LifeText.any(view.title()));
        teen_pro_YT_view = view;
    }

    long pos() { return teen_pro_YT_view.pos(); }

    void received(LifePayloads.Building view) {
        boolean same = view.tab() == teen_pro_YT_view.tab() && view.tabs().size() == teen_pro_YT_view.tabs().size() && view.lines().size() == teen_pro_YT_view.lines().size();
        teen_pro_YT_view = view;
        if (!same) {
            teen_pro_YT_textOffset = 0;
            teen_pro_YT_choiceOffset = 0;
        }
        if (minecraft != null) init();
    }

    @Override
    protected void init() {
        int tabs = teen_pro_YT_view.tabs().isEmpty() ? 0 : teen_pro_YT_TAB_WIDTH;
        teen_pro_YT_panelWidth = Math.min(teen_pro_YT_WIDTH, width - 12 - tabs);
        teen_pro_YT_panelHeight = Math.min(teen_pro_YT_HEIGHT, height - 12);
        teen_pro_YT_left = (width - teen_pro_YT_panelWidth + tabs) / 2;
        teen_pro_YT_top = (height - teen_pro_YT_panelHeight) / 2;
        rebuild();
    }

    private int buttonWidth() { return Math.min(teen_pro_YT_BUTTON, teen_pro_YT_panelWidth / 2 - 18); }

    private int spine() { return teen_pro_YT_left + teen_pro_YT_panelWidth - buttonWidth() - 22; }

    private int textWidth() { return Math.max(40, spine() - teen_pro_YT_left - 22); }

    private int textCapacity() { return Math.max(1, (teen_pro_YT_panelHeight - 40 - 22) / teen_pro_YT_LINE); }

    private int choiceCapacity() { return Math.max(1, (teen_pro_YT_panelHeight - 18 - 34) / teen_pro_YT_STEP); }

    private void rebuild() {
        clearWidgets();
        layout();
        List<LifePayloads.Choice> choices = teen_pro_YT_view.choices();
        int capacity = choiceCapacity();
        teen_pro_YT_choiceOffset = Math.max(0, Math.min(teen_pro_YT_choiceOffset, Math.max(0, choices.size() - capacity)));
        int buttonWidth = buttonWidth();
        int x = teen_pro_YT_left + teen_pro_YT_panelWidth - 12 - buttonWidth;
        int y = teen_pro_YT_top + 14;
        for (int i = teen_pro_YT_choiceOffset; i < Math.min(choices.size(), teen_pro_YT_choiceOffset + capacity); i++) {
            LifePayloads.Choice choice = choices.get(i);
            Button button = addRenderableWidget(Button.builder(LifeText.any(choice.label()), ignored -> chosen(choice.id())).bounds(x, y, buttonWidth, 18).build());
            button.active = choice.enabled();
            y += teen_pro_YT_STEP;
        }
        addRenderableWidget(Button.builder(Component.translatable("screen.colonyloom.life.close"), ignored -> onClose())
                .bounds(teen_pro_YT_left + teen_pro_YT_panelWidth - 12 - 70, teen_pro_YT_top + teen_pro_YT_panelHeight - 30, 70, 18).build());
    }

    private void chosen(String id) {
        if (id.startsWith(teen_pro_YT_CARD)) {
            try {
                LifeClient.card(UUID.fromString(id.substring(teen_pro_YT_CARD.length())));
            } catch (IllegalArgumentException malformed) {
                return;
            }
            return;
        }
        LifeClient.building(teen_pro_YT_view.pos(), id);
    }

    private void layout() {
        teen_pro_YT_rows.clear();
        atlas.read(teen_pro_YT_view);
        if (atlas.active()) return;
        int available = textWidth();
        if (!teen_pro_YT_view.notice().isEmpty()) {
            for (FormattedCharSequence part : font.split(LifeText.any(teen_pro_YT_view.notice()), available)) teen_pro_YT_rows.add(new Row(part, null, teen_pro_YT_NOTICE, -1));
            teen_pro_YT_rows.add(new Row(null, null, teen_pro_YT_INK, -1));
        }
        for (LifePayloads.Line line : teen_pro_YT_view.lines()) {
            Component label = LifeText.any(line.label());
            Component value = line.value().isEmpty() ? null : LifeText.any(line.value());
            int reserved = line.bar() >= 0 ? teen_pro_YT_BAR + 4 : 0;
            if (value == null ? font.width(label) <= available - reserved : font.width(label) + 8 + font.width(value) <= available - reserved) {
                teen_pro_YT_rows.add(new Row(label.getVisualOrderText(), value == null ? null : value.getVisualOrderText(), teen_pro_YT_INK, line.bar()));
                continue;
            }
            List<FormattedCharSequence> head = font.split(label, available - reserved);
            for (int i = 0; i < head.size(); i++) teen_pro_YT_rows.add(new Row(head.get(i), null, teen_pro_YT_INK, i == 0 && value == null ? line.bar() : -1));
            if (value == null) continue;
            List<FormattedCharSequence> tail = font.split(value, available - 8 - reserved);
            for (int i = 0; i < tail.size(); i++) teen_pro_YT_rows.add(new Row(null, tail.get(i), teen_pro_YT_INK, i == 0 ? line.bar() : -1));
        }
    }

    private static int barColor(int bar) { return bar >= 100 ? 0xFF4E8A3A : 0xff426531; }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        int left = teen_pro_YT_left, top = teen_pro_YT_top, w = teen_pro_YT_panelWidth, h = teen_pro_YT_panelHeight, spine = spine();
        tabs(graphics, mouseX, mouseY);
        graphics.fill(left, top, left + w, top + h, teen_pro_YT_COVER);
        graphics.renderOutline(left, top, w, h, teen_pro_YT_COVER_EDGE);
        graphics.fill(spine,top+8,spine+1,top+h-8,teen_pro_YT_RULE);
        int textLeft = left + 14, textRight = textLeft + textWidth();
        graphics.drawString(font, LifeText.any(teen_pro_YT_view.title()), textLeft, top + 13, teen_pro_YT_TITLE, false);
        graphics.drawString(font, Component.literal(teen_pro_YT_view.subtitle()), textLeft, top + 24, teen_pro_YT_FAINT, false);
        graphics.fill(textLeft, top + 35, textRight, top + 36, teen_pro_YT_RULE);
        int capacity = textCapacity();
        int total = teen_pro_YT_rows.size();
        teen_pro_YT_textOffset = Math.max(0, Math.min(teen_pro_YT_textOffset, Math.max(0, total - capacity)));
        int y = top + 40;
        graphics.enableScissor(textLeft, top + 38, textRight, top + h - 20);
        for (int i = teen_pro_YT_textOffset; i < Math.min(total, teen_pro_YT_textOffset + capacity); i++) {
            Row row = teen_pro_YT_rows.get(i);
            int valueRight = row.bar() >= 0 ? textRight - teen_pro_YT_BAR - 4 : textRight;
            if (row.label() != null) graphics.drawString(font, row.label(), textLeft, y + 1, row.color(), false);
            if (row.value() != null) graphics.drawString(font, row.value(), row.label() == null ? textLeft + 8 : valueRight - font.width(row.value()), y + 1, teen_pro_YT_VALUE, false);
            if (row.bar() >= 0) {
                int barLeft = textRight - teen_pro_YT_BAR;
                graphics.fill(barLeft, y + 2, textRight, y + 9, 0xff777777);
                graphics.fill(barLeft, y + 2, barLeft + teen_pro_YT_BAR * Math.min(100, row.bar()) / 100, y + 9, barColor(row.bar()));
                graphics.renderOutline(barLeft - 1, y + 1, teen_pro_YT_BAR + 2, 9, teen_pro_YT_RULE);
            }
            y += teen_pro_YT_LINE;
        }
        graphics.disableScissor();
        if (total > capacity) {
            String more = (teen_pro_YT_textOffset + 1) + "-" + Math.min(total, teen_pro_YT_textOffset + capacity) + " / " + total;
            graphics.drawString(font, more, textLeft, top + h - 18, teen_pro_YT_FAINT, false);
        }
        if (atlas.active()) atlas.render(graphics,font,teen_pro_YT_view,textLeft,top+40,textWidth(),h-47,mouseX,mouseY);
        int choices = teen_pro_YT_view.choices().size();
        if (choices > choiceCapacity()) {
            String more = (teen_pro_YT_choiceOffset + 1) + "-" + Math.min(choices, teen_pro_YT_choiceOffset + choiceCapacity()) + " / " + choices;
            graphics.drawString(font, more, left + w - 12 - buttonWidth(), top + h - 25, teen_pro_YT_FAINT, false);
        }
        for (var child : children()) if (child instanceof Renderable widget) widget.render(graphics, mouseX, mouseY, partialTick);
    }

    private int tabTop(int index) { return teen_pro_YT_top + 12 + index * teen_pro_YT_TAB_STEP; }

    private int tabAt(double mouseX, double mouseY) {
        List<String> tabs = teen_pro_YT_view.tabs();
        if (tabs.isEmpty() || mouseX < teen_pro_YT_left - teen_pro_YT_TAB_WIDTH || mouseX >= teen_pro_YT_left) return -1;
        for (int i = 0; i < tabs.size(); i++) if (mouseY >= tabTop(i) && mouseY < tabTop(i) + teen_pro_YT_TAB_STEP - 3) return i;
        return -1;
    }

    private void tabs(GuiGraphics graphics, int mouseX, int mouseY) {
        List<String> tabs = teen_pro_YT_view.tabs();
        int hovered = tabAt(mouseX, mouseY);
        for (int i = 0; i < tabs.size(); i++) {
            boolean active = i == teen_pro_YT_view.tab();
            int x0=teen_pro_YT_left-teen_pro_YT_TAB_WIDTH,y0=tabTop(i);
            graphics.blitSprite(net.minecraft.resources.ResourceLocation.withDefaultNamespace(
                    active?"widget/button_disabled":i==hovered?"widget/button_highlighted":"widget/button"),
                    x0,y0,teen_pro_YT_TAB_WIDTH,teen_pro_YT_TAB_STEP-2);
            Component name = LifeText.any(tabs.get(i));
            List<FormattedCharSequence> fitted = font.split(name, teen_pro_YT_TAB_WIDTH - 12);
            if (!fitted.isEmpty()) graphics.drawString(font, fitted.getFirst(), x0 + 6, y0 + 4, active ? 0xFFFFFF : 0xF0F0F0, active);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int tab = button == 0 ? tabAt(mouseX, mouseY) : -1;
        if (tab >= 0) {
            if (minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            if (tab != teen_pro_YT_view.tab()) LifeClient.building(teen_pro_YT_view.pos(), teen_pro_YT_TAB + tab);
            return true;
        }
        String pick=atlas.click(mouseX,mouseY,button);
        if (pick!=null) { chosen(pick); return true; }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = scrollY < 0 ? 1 : -1;
        if (mouseX >= spine()) {
            int next = Math.max(0, Math.min(Math.max(0, teen_pro_YT_view.choices().size() - choiceCapacity()), teen_pro_YT_choiceOffset + step));
            if (next != teen_pro_YT_choiceOffset) {
                teen_pro_YT_choiceOffset = next;
                rebuild();
            }
        } else {
            teen_pro_YT_textOffset = Math.max(0, Math.min(Math.max(0, teen_pro_YT_rows.size() - textCapacity()), teen_pro_YT_textOffset + step));
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
