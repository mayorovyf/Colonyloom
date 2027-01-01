package colonyloom.minecraft.life.net;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public final class LifePayloads {
    public static final String teen_pro_YT_NAMESPACE = "teen_pro_yt";
    public static final String teen_pro_YT_VERSION = "4";
    public static final int teen_pro_YT_TEXT = 2048;
    public static final int teen_pro_YT_ID = 128;
    public static final int teen_pro_YT_ROWS = 50;
    public static final int teen_pro_YT_TABS = 4;
    public static final int teen_pro_YT_CARD_TABS = 8;
    public static final int teen_pro_YT_CARD_LINES = 40;
    public static final int teen_pro_YT_CHOICES = 32;
    public static final int teen_pro_YT_BUILDING_LINES = 64;

    private LifePayloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(teen_pro_YT_NAMESPACE, name));
    }

    private static <T> StreamCodec<RegistryFriendlyByteBuf, T> codec(int limit, Function<RegistryFriendlyByteBuf, T> decode, BiConsumer<RegistryFriendlyByteBuf, T> encode) {
        return new StreamCodec<>() {
            public T decode(RegistryFriendlyByteBuf buffer) {
                if (buffer.readableBytes() > limit) throw new IllegalArgumentException("PAYLOAD_LIMIT");
                T result = decode.apply(buffer);
                if (buffer.isReadable()) throw new IllegalArgumentException("INVALID_PAYLOAD");
                return result;
            }
            public void encode(RegistryFriendlyByteBuf buffer, T value) {
                int start = buffer.writerIndex();
                encode.accept(buffer, value);
                if (buffer.writerIndex() - start > limit) throw new IllegalArgumentException("PAYLOAD_LIMIT");
            }
        };
    }

    private static UUID optional(RegistryFriendlyByteBuf buffer) { return buffer.readBoolean() ? buffer.readUUID() : null; }

    private static void optional(RegistryFriendlyByteBuf buffer, UUID value) {
        buffer.writeBoolean(value != null);
        if (value != null) buffer.writeUUID(value);
    }

    private static String bounded(String value, int limit) {
        if (value == null) return "";
        return value.length() > limit ? value.substring(0, limit) : value;
    }

    public record Bearing(boolean valid,int x,int z) implements CustomPacketPayload {
        public static final Type<Bearing> TYPE=LifePayloads.type("village_bearing");
        public static final StreamCodec<RegistryFriendlyByteBuf,Bearing> CODEC=codec(9,
                b -> new Bearing(b.readBoolean(),b.readInt(),b.readInt()),
                (b,v) -> { b.writeBoolean(v.valid()); b.writeInt(v.x()); b.writeInt(v.z()); });
        public Type<Bearing> type() { return TYPE; }
    }

    public record Outfit(int entityId, String outfit) implements CustomPacketPayload {
        public static final Type<Outfit> teen_pro_YT_TYPE = LifePayloads.type("outfit");
        public static final StreamCodec<RegistryFriendlyByteBuf, Outfit> teen_pro_YT_CODEC = codec(256,
                buffer -> new Outfit(buffer.readVarInt(), buffer.readUtf(teen_pro_YT_ID)),
                (buffer, value) -> { buffer.writeVarInt(value.entityId); buffer.writeUtf(value.outfit, teen_pro_YT_ID); });
        public Outfit { outfit = bounded(outfit, teen_pro_YT_ID); }
        public Type<Outfit> type() { return teen_pro_YT_TYPE; }
    }

    public record Speech(int entityId, String spec) implements CustomPacketPayload {
        public static final Type<Speech> teen_pro_YT_TYPE = LifePayloads.type("speech");
        public static final StreamCodec<RegistryFriendlyByteBuf, Speech> teen_pro_YT_CODEC = codec(teen_pro_YT_TEXT * 3 + 16,
                buffer -> new Speech(buffer.readVarInt(), buffer.readUtf(teen_pro_YT_TEXT)),
                (buffer, value) -> { buffer.writeVarInt(value.entityId); buffer.writeUtf(value.spec, teen_pro_YT_TEXT); });
        public Speech { spec = bounded(spec, teen_pro_YT_TEXT); }
        public Type<Speech> type() { return teen_pro_YT_TYPE; }
    }

    public record ViewRequest(UUID colony, int tab, int page) implements CustomPacketPayload {
        public static final Type<ViewRequest> teen_pro_YT_TYPE = LifePayloads.type("view_request");
        public static final StreamCodec<RegistryFriendlyByteBuf, ViewRequest> teen_pro_YT_CODEC = codec(64,
                buffer -> new ViewRequest(optional(buffer), buffer.readVarInt(), buffer.readVarInt()),
                (buffer, value) -> { optional(buffer, value.colony); buffer.writeVarInt(value.tab); buffer.writeVarInt(value.page); });
        public ViewRequest {
            if (tab < 0 || tab >= teen_pro_YT_TABS || page < 0 || page > 10_000) throw new IllegalArgumentException("INVALID_VIEW_REQUEST");
        }
        public Type<ViewRequest> type() { return teen_pro_YT_TYPE; }
    }

    public record Row(UUID id, String name, String state, String reason, String detail) {
        public Row {
            name = bounded(name, teen_pro_YT_TEXT); state = bounded(state, teen_pro_YT_TEXT);
            reason = bounded(reason, teen_pro_YT_TEXT); detail = bounded(detail, teen_pro_YT_TEXT);
        }
    }

    public record View(UUID colony, String colonyName, int tab, int page, int pages, List<Row> rows, String notice, boolean open) implements CustomPacketPayload {
        public static final Type<View> teen_pro_YT_TYPE = LifePayloads.type("view");
        public static final StreamCodec<RegistryFriendlyByteBuf, View> teen_pro_YT_CODEC = codec(teen_pro_YT_ROWS * (16 + 4 * (teen_pro_YT_TEXT * 3 + 4)) + 4096,
                buffer -> {
                    UUID colony = optional(buffer);
                    String name = buffer.readUtf(teen_pro_YT_TEXT);
                    int tab = buffer.readVarInt(), page = buffer.readVarInt(), pages = buffer.readVarInt();
                    int count = buffer.readVarInt();
                    if (count < 0 || count > teen_pro_YT_ROWS) throw new IllegalArgumentException("VIEW_LIMIT");
                    List<Row> rows = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) rows.add(new Row(buffer.readUUID(), buffer.readUtf(teen_pro_YT_TEXT), buffer.readUtf(teen_pro_YT_TEXT),
                            buffer.readUtf(teen_pro_YT_TEXT), buffer.readUtf(teen_pro_YT_TEXT)));
                    return new View(colony, name, tab, page, pages, rows, buffer.readUtf(teen_pro_YT_TEXT), buffer.readBoolean());
                },
                (buffer, value) -> {
                    optional(buffer, value.colony);
                    buffer.writeUtf(value.colonyName, teen_pro_YT_TEXT);
                    buffer.writeVarInt(value.tab); buffer.writeVarInt(value.page); buffer.writeVarInt(value.pages);
                    buffer.writeVarInt(value.rows.size());
                    for (Row row : value.rows) {
                        buffer.writeUUID(row.id());
                        buffer.writeUtf(row.name(), teen_pro_YT_TEXT); buffer.writeUtf(row.state(), teen_pro_YT_TEXT);
                        buffer.writeUtf(row.reason(), teen_pro_YT_TEXT); buffer.writeUtf(row.detail(), teen_pro_YT_TEXT);
                    }
                    buffer.writeUtf(value.notice, teen_pro_YT_TEXT);
                    buffer.writeBoolean(value.open);
                });
        public View {
            colonyName = bounded(colonyName, teen_pro_YT_TEXT);
            notice = bounded(notice, teen_pro_YT_TEXT);
            rows = List.copyOf(rows);
            if (rows.size() > teen_pro_YT_ROWS || tab < 0 || tab >= teen_pro_YT_TABS || page < 0 || pages < 1) throw new IllegalArgumentException("VIEW_LIMIT");
        }
        public Type<View> type() { return teen_pro_YT_TYPE; }
        public View opened() { return new View(colony, colonyName, tab, page, pages, rows, notice, true); }
    }

    public record Line(String label, String value, int bar) {
        public Line {
            label = bounded(label, teen_pro_YT_TEXT); value = bounded(value, teen_pro_YT_TEXT);
            if (bar < -1 || bar > 100) throw new IllegalArgumentException("CARD_BAR");
        }
    }

    public record Tab(String title, List<Line> lines) {
        public Tab {
            title = bounded(title, teen_pro_YT_ID);
            lines = List.copyOf(lines);
            if (lines.size() > teen_pro_YT_CARD_LINES) throw new IllegalArgumentException("CARD_LIMIT");
        }
    }

    public record Card(int entityId, UUID lifeId, String name, String subtitle, List<Tab> tabs, boolean inventory) implements CustomPacketPayload {
        public static final Type<Card> teen_pro_YT_TYPE = LifePayloads.type("card");
        public static final StreamCodec<RegistryFriendlyByteBuf, Card> teen_pro_YT_CODEC = codec(teen_pro_YT_CARD_TABS * (teen_pro_YT_ID * 3 + 8 + teen_pro_YT_CARD_LINES * (2 * (teen_pro_YT_TEXT * 3 + 4) + 8)) + 4096,
                buffer -> {
                    int entityId = buffer.readVarInt();
                    UUID lifeId = buffer.readUUID();
                    String name = buffer.readUtf(teen_pro_YT_TEXT), subtitle = buffer.readUtf(teen_pro_YT_TEXT);
                    int count = buffer.readVarInt();
                    if (count < 0 || count > teen_pro_YT_CARD_TABS) throw new IllegalArgumentException("CARD_LIMIT");
                    List<Tab> tabs = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        String title = buffer.readUtf(teen_pro_YT_ID);
                        int lines = buffer.readVarInt();
                        if (lines < 0 || lines > teen_pro_YT_CARD_LINES) throw new IllegalArgumentException("CARD_LIMIT");
                        List<Line> read = new ArrayList<>(lines);
                        for (int j = 0; j < lines; j++) read.add(new Line(buffer.readUtf(teen_pro_YT_TEXT), buffer.readUtf(teen_pro_YT_TEXT), buffer.readVarInt() - 1));
                        tabs.add(new Tab(title, read));
                    }
                    return new Card(entityId, lifeId, name, subtitle, tabs, buffer.readBoolean());
                },
                (buffer, value) -> {
                    buffer.writeVarInt(value.entityId);
                    buffer.writeUUID(value.lifeId);
                    buffer.writeUtf(value.name, teen_pro_YT_TEXT); buffer.writeUtf(value.subtitle, teen_pro_YT_TEXT);
                    buffer.writeVarInt(value.tabs.size());
                    for (Tab tab : value.tabs) {
                        buffer.writeUtf(tab.title(), teen_pro_YT_ID);
                        buffer.writeVarInt(tab.lines().size());
                        for (Line line : tab.lines()) {
                            buffer.writeUtf(line.label(), teen_pro_YT_TEXT); buffer.writeUtf(line.value(), teen_pro_YT_TEXT); buffer.writeVarInt(line.bar() + 1);
                        }
                    }
                    buffer.writeBoolean(value.inventory);
                });
        public Card {
            name = bounded(name, teen_pro_YT_TEXT); subtitle = bounded(subtitle, teen_pro_YT_TEXT);
            Objects.requireNonNull(lifeId, "lifeId");
            tabs = List.copyOf(tabs);
            if (tabs.size() > teen_pro_YT_CARD_TABS) throw new IllegalArgumentException("CARD_LIMIT");
        }
        public Type<Card> type() { return teen_pro_YT_TYPE; }
    }

    public record Timetable(UUID lifeId,String previous,String next) implements CustomPacketPayload {
        public static final Type<Timetable> TYPE=LifePayloads.type("timetable");
        public static final StreamCodec<RegistryFriendlyByteBuf,Timetable> CODEC=codec(192,
                b->new Timetable(b.readUUID(),b.readUtf(24),b.readUtf(24)),
                (b,v)->{b.writeUUID(v.lifeId());b.writeUtf(v.previous(),24);b.writeUtf(v.next(),24);});
        public Timetable {
            Objects.requireNonNull(lifeId);
            if (!valid(previous) || !valid(next)) throw new IllegalArgumentException("Invalid day plan");
        }
        private static boolean valid(String text) {return text!=null && (text.isEmpty() || text.matches("[SWL]{24}"));}
        public Type<Timetable> type(){return TYPE;}
    }

    public record CardRequest(UUID lifeId) implements CustomPacketPayload {
        public static final Type<CardRequest> teen_pro_YT_TYPE = LifePayloads.type("card_request");
        public static final StreamCodec<RegistryFriendlyByteBuf, CardRequest> teen_pro_YT_CODEC = codec(32,
                buffer -> new CardRequest(buffer.readUUID()), (buffer, value) -> buffer.writeUUID(value.lifeId));
        public CardRequest { Objects.requireNonNull(lifeId, "lifeId"); }
        public Type<CardRequest> type() { return teen_pro_YT_TYPE; }
    }

    public record Action(int kind, int entityId, UUID colony) implements CustomPacketPayload {
        public static final int teen_pro_YT_INVENTORY = 0, teen_pro_YT_MANAGE = 1;
        public static final Type<Action> teen_pro_YT_TYPE = LifePayloads.type("action");
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> teen_pro_YT_CODEC = codec(64,
                buffer -> new Action(buffer.readVarInt(), buffer.readVarInt(), optional(buffer)),
                (buffer, value) -> { buffer.writeVarInt(value.kind); buffer.writeVarInt(value.entityId); optional(buffer, value.colony); });
        public Action { if (kind < teen_pro_YT_INVENTORY || kind > teen_pro_YT_MANAGE) throw new IllegalArgumentException("INVALID_ACTION"); }
        public Type<Action> type() { return teen_pro_YT_TYPE; }
    }

    public record Choice(String id, String label, boolean enabled) {
        public Choice {
            Objects.requireNonNull(id, "id");
            if (id.isEmpty() || id.length() > teen_pro_YT_ID) throw new IllegalArgumentException("CHOICE_ID");
            label = bounded(label, teen_pro_YT_TEXT);
        }
    }

    public record Building(long pos, String title, String subtitle, List<String> tabs, int tab, List<Line> lines, List<Choice> choices, String notice) implements CustomPacketPayload {
        public static final Type<Building> teen_pro_YT_TYPE = LifePayloads.type("building");
        public static final StreamCodec<RegistryFriendlyByteBuf, Building> teen_pro_YT_CODEC = codec(
                (teen_pro_YT_BUILDING_LINES * 2 + teen_pro_YT_CHOICES + teen_pro_YT_CARD_TABS + 3) * (teen_pro_YT_TEXT * 3 + 8) + teen_pro_YT_CHOICES * (teen_pro_YT_ID * 3 + 8) + 4096,
                buffer -> {
                    long pos = buffer.readLong();
                    String title = buffer.readUtf(teen_pro_YT_TEXT), subtitle = buffer.readUtf(teen_pro_YT_TEXT);
                    int count = buffer.readVarInt();
                    if (count < 0 || count > teen_pro_YT_CARD_TABS) throw new IllegalArgumentException("BUILDING_LIMIT");
                    List<String> tabs = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) tabs.add(buffer.readUtf(teen_pro_YT_TEXT));
                    int tab = buffer.readVarInt();
                    count = buffer.readVarInt();
                    if (count < 0 || count > teen_pro_YT_BUILDING_LINES) throw new IllegalArgumentException("BUILDING_LIMIT");
                    List<Line> lines = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) lines.add(new Line(buffer.readUtf(teen_pro_YT_TEXT), buffer.readUtf(teen_pro_YT_TEXT), buffer.readVarInt() - 1));
                    count = buffer.readVarInt();
                    if (count < 0 || count > teen_pro_YT_CHOICES) throw new IllegalArgumentException("BUILDING_LIMIT");
                    List<Choice> choices = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) choices.add(new Choice(buffer.readUtf(teen_pro_YT_ID), buffer.readUtf(teen_pro_YT_TEXT), buffer.readBoolean()));
                    return new Building(pos, title, subtitle, tabs, tab, lines, choices, buffer.readUtf(teen_pro_YT_TEXT));
                },
                (buffer, value) -> {
                    buffer.writeLong(value.pos);
                    buffer.writeUtf(value.title, teen_pro_YT_TEXT); buffer.writeUtf(value.subtitle, teen_pro_YT_TEXT);
                    buffer.writeVarInt(value.tabs.size());
                    for (String tab : value.tabs) buffer.writeUtf(tab, teen_pro_YT_TEXT);
                    buffer.writeVarInt(value.tab);
                    buffer.writeVarInt(value.lines.size());
                    for (Line line : value.lines) {
                        buffer.writeUtf(line.label(), teen_pro_YT_TEXT); buffer.writeUtf(line.value(), teen_pro_YT_TEXT); buffer.writeVarInt(line.bar() + 1);
                    }
                    buffer.writeVarInt(value.choices.size());
                    for (Choice choice : value.choices) {
                        buffer.writeUtf(choice.id(), teen_pro_YT_ID); buffer.writeUtf(choice.label(), teen_pro_YT_TEXT); buffer.writeBoolean(choice.enabled());
                    }
                    buffer.writeUtf(value.notice, teen_pro_YT_TEXT);
                });
        public Building {
            title = bounded(title, teen_pro_YT_TEXT); subtitle = bounded(subtitle, teen_pro_YT_TEXT); notice = bounded(notice, teen_pro_YT_TEXT);
            List<String> names = new ArrayList<>(tabs.size());
            for (String name : tabs) names.add(bounded(name, teen_pro_YT_TEXT));
            tabs = List.copyOf(names);
            lines = List.copyOf(lines);
            choices = List.copyOf(choices);
            if (lines.size() > teen_pro_YT_BUILDING_LINES || choices.size() > teen_pro_YT_CHOICES || tabs.size() > teen_pro_YT_CARD_TABS
                    || tab < 0 || tab >= Math.max(1, tabs.size())) throw new IllegalArgumentException("BUILDING_LIMIT");
        }
        public Building(long pos, String title, String subtitle, List<Line> lines, List<Choice> choices, String notice) {
            this(pos, title, subtitle, List.of(), 0, lines, choices, notice);
        }
        public Type<Building> type() { return teen_pro_YT_TYPE; }
    }

    public record BuildingAction(long pos, String id) implements CustomPacketPayload {
        public static final Type<BuildingAction> teen_pro_YT_TYPE = LifePayloads.type("building_action");
        public static final StreamCodec<RegistryFriendlyByteBuf, BuildingAction> teen_pro_YT_CODEC = codec(teen_pro_YT_ID * 3 + 16,
                buffer -> new BuildingAction(buffer.readLong(), buffer.readUtf(teen_pro_YT_ID)),
                (buffer, value) -> { buffer.writeLong(value.pos); buffer.writeUtf(value.id, teen_pro_YT_ID); });
        public BuildingAction {
            Objects.requireNonNull(id, "id");
            if (id.isEmpty() || id.length() > teen_pro_YT_ID) throw new IllegalArgumentException("INVALID_ACTION");
        }
        public Type<BuildingAction> type() { return teen_pro_YT_TYPE; }
    }
}
