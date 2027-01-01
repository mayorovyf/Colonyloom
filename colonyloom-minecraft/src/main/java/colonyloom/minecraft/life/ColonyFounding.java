package colonyloom.minecraft.life;

import colonyloom.core.colony.ColonyRegistry;
import colonyloom.core.colony.ColonyRuntime;
import colonyloom.core.colony.MemberRank;
import colonyloom.core.colony.WorldPosition;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class ColonyFounding {
    static final Pattern teen_pro_YT_FOUNDED = Pattern.compile("colony=([0-9a-fA-F-]{36})");
    static final int teen_pro_YT_NAME = 32;
    static final int teen_pro_YT_SPOT_RADIUS = 6;

    public record Settings(int radius, int starters, boolean russian) {
        public Settings {
            if (radius < 8 || radius > 64) throw new IllegalArgumentException("Town hall radius must be 8..64");
            if (starters < 0 || starters > 3) throw new IllegalArgumentException("Starter citizens must be 0..3");
        }
    }

    private ColonyFounding() {}

    public static boolean placed(MinecraftServer server, ColonyRegistry registry, ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack, Settings settings) {
        if (!(level.getBlockEntity(pos) instanceof ColonyBlockEntity hall)) return true;
        ColonyRuntime here = colonyAt(registry, level, pos);
        if (here != null) {
            MemberRank rank = here.rank(player.getUUID());
            if (rank != MemberRank.OWNER && rank != MemberRank.MANAGER && !player.hasPermissions(2)) {
                player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.foreign", here.name()).withStyle(ChatFormatting.RED));
                return false;
            }
            hall.colony(here.colonyId());
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.bound", here.name()));
            player.sendSystemMessage(id(here.colonyId()));
            return true;
        }
        if (registry.hasVillage(player.getUUID())) {
            player.sendSystemMessage(Component.translatable("village.colonyloom.limit").withStyle(ChatFormatting.RED));
            return false;
        }
        String name = name(player, stack, settings);
        int radius = settings.radius();
        String command = "colonyloom colony create " + quote(name) + " " + (pos.getX() - radius) + " " + pos.getY() + " " + (pos.getZ() - radius)
                + " " + (pos.getX() + radius - 1) + " " + pos.getY() + " " + (pos.getZ() + radius - 1);
        List<String> answer = LifeCitizens.run(server, player.createCommandSourceStack(), command);
        UUID colonyId = parse(answer);
        if (colonyId == null) {
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.refused", answer.isEmpty() ? "?" : String.join(" / ", answer)).withStyle(ChatFormatting.RED));
            return false;
        }
        hall.colony(colonyId);
        int expected = Pioneers.schedule(level, colonyId, settings.starters());
        player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.founded", name, radius * 2, radius * 2, expected).withStyle(ChatFormatting.GREEN));
        player.sendSystemMessage(id(colonyId));
        return true;
    }

    private static Component id(UUID colonyId) {
        String text = colonyId.toString();
        return Component.translatable("screen.colonyloom.hall.id", Component.literal(text).withStyle(style -> style.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, text)).withUnderlined(true)));
    }

    public static UUID colonyOf(ColonyRegistry registry, ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof ColonyBlockEntity hall)) return null;
        UUID bound = hall.colony();
        if (bound != null && find(registry, bound) != null) return bound;
        ColonyRuntime here = colonyAt(registry, level, pos);
        if (here == null) return null;
        hall.colony(here.colonyId());
        return here.colonyId();
    }

    public static ColonyRuntime find(ColonyRegistry registry, UUID colonyId) {
        if (colonyId == null) return null;
        for (ColonyRuntime colony : registry.colonies()) if (colony.colonyId().equals(colonyId)) return colony;
        return null;
    }

    public static ColonyRuntime colonyAt(ColonyRegistry registry, ServerLevel level, BlockPos pos) {
        WorldPosition here = new WorldPosition(level.dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ());
        for (ColonyRuntime colony : registry.colonies()) if (colony.territory().contains(here)) return colony;
        return null;
    }

    static UUID parse(List<String> answer) {
        for (String line : answer) {
            Matcher matcher = teen_pro_YT_FOUNDED.matcher(line);
            if (!matcher.find()) continue;
            try {
                return UUID.fromString(matcher.group(1));
            } catch (IllegalArgumentException malformed) {
                return null;
            }
        }
        return null;
    }

    static String quote(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String name(ServerPlayer player, ItemStack stack, Settings settings) {
        Component custom = stack.get(DataComponents.CUSTOM_NAME);
        String name = custom == null ? "" : custom.getString().strip();
        if (name.isEmpty()) {
            String owner = player.getGameProfile().getName();
            name = settings.russian() ? "Колония " + owner : owner + "'s colony";
        }
        return name.length() > teen_pro_YT_NAME ? name.substring(0, teen_pro_YT_NAME) : name;
    }

    static List<BlockPos> spots(ServerLevel level, BlockPos center, int count) {
        List<BlockPos> found = new ArrayList<>();
        if (count <= 0) return found;
        for (int ring = 2; ring <= teen_pro_YT_SPOT_RADIUS && found.size() < count; ring++) {
            for (int dx = -ring; dx <= ring && found.size() < count; dx++) {
                for (int dz = -ring; dz <= ring && found.size() < count; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring || (dx + dz) % 2 != 0) continue;
                    for (int dy = 1; dy >= -2; dy--) {
                        BlockPos feet = center.offset(dx, dy, dz);
                        if (standable(level, feet)) {
                            found.add(feet);
                            break;
                        }
                    }
                }
            }
        }
        return found;
    }

    static boolean standable(ServerLevel level, BlockPos feet) {
        if (!level.isLoaded(feet) || !level.isLoaded(feet.below())) return false;
        return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty() && level.getBlockState(feet).getFluidState().isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP);
    }
}
