package colonyloom.minecraft.life.client;

import colonyloom.minecraft.life.net.LifePayloads;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class LifeClient {
    private static Consumer<CustomPacketPayload> teen_pro_YT_sender = payload -> {};
    private static LifePayloads.View teen_pro_YT_view;

    private LifeClient() {}

    public static void sender(Consumer<CustomPacketPayload> sender) { teen_pro_YT_sender = Objects.requireNonNull(sender); }

    public static void request(UUID colony, int tab, int page) {
        teen_pro_YT_sender.accept(new LifePayloads.ViewRequest(colony, tab, page));
    }

    public static void view(LifePayloads.View view) {
        teen_pro_YT_view = view;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof LifeScreen screen) screen.received(view);
        else if (view.open() && minecraft.player != null) minecraft.setScreen(new LifeScreen(view.colony(), null));
    }

    public static void card(UUID lifeId) {
        if (lifeId != null) teen_pro_YT_sender.accept(new LifePayloads.CardRequest(lifeId));
    }

    static void timetable(UUID id,String before,String after) {
        teen_pro_YT_sender.accept(new LifePayloads.Timetable(id,before,after));
    }

    public static void action(int kind, int entityId, UUID colony) {
        teen_pro_YT_sender.accept(new LifePayloads.Action(kind, entityId, colony));
    }

    static void card(LifePayloads.Card card) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        if (minecraft.screen instanceof CitizenScreen open && open.update(card)) return;
        Screen back = minecraft.screen instanceof LifeScreen || minecraft.screen instanceof BuildingScreen || minecraft.screen instanceof DeskScreen ? minecraft.screen
                : minecraft.screen instanceof CitizenScreen citizen ? citizen.back() : null;
        minecraft.setScreen(new CitizenScreen(card, back));
    }

    public static void building(long pos, String id) {
        teen_pro_YT_sender.accept(new LifePayloads.BuildingAction(pos, id));
    }

    static void building(LifePayloads.Building building) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        if (DeskScreen.accepts(building)) {
            if (minecraft.screen instanceof DeskScreen desk && desk.matches(building)) desk.receive(building);
            else minecraft.setScreen(new DeskScreen(building));
            return;
        }
        if (minecraft.screen instanceof BuildingScreen screen && screen.pos() == building.pos()) screen.received(building);
        else minecraft.setScreen(new BuildingScreen(building));
    }

    public static LifePayloads.View view() { return teen_pro_YT_view; }

    public static void open(UUID colony) {
        open(colony, null);
    }

    public static void open(UUID colony, Supplier<Screen> back) {
        Minecraft.getInstance().setScreen(new LifeScreen(colony, back));
    }

    public static void clear() {
        teen_pro_YT_view = null;
        ResidentVisuals.clear();
    }

    public static void handle(CustomPacketPayload payload) {
        if (payload instanceof LifePayloads.Outfit outfit) ResidentVisuals.outfit(outfit.entityId(), outfit.outfit());
        else if (payload instanceof LifePayloads.Speech speech) ResidentVisuals.speech(speech.entityId(), speech.spec());
        else if (payload instanceof LifePayloads.View view) view(view);
        else if (payload instanceof LifePayloads.Card card) card(card);
        else if (payload instanceof LifePayloads.Building building) building(building);
    }
}
