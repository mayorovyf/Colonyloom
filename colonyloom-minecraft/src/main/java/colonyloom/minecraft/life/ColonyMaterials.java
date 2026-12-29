package colonyloom.minecraft.life;

import colonyloom.core.life.structure.BuildMaterial;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class ColonyMaterials {
    static final String teen_pro_YT_NAMESPACE = "colonyloom";
    private static final Map<BuildMaterial, TagKey<Item>> teen_pro_YT_TAGS = new EnumMap<>(BuildMaterial.class);

    static {
        for (BuildMaterial material : BuildMaterial.values())
            if (material != BuildMaterial.CLEAR)
                teen_pro_YT_TAGS.put(material, TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(teen_pro_YT_NAMESPACE, "structure/" + material.id())));
    }

    private ColonyMaterials() {}

    public static TagKey<Item> tag(BuildMaterial material) { return teen_pro_YT_TAGS.get(material); }

    public static String key(BuildMaterial material) { return "colonyloom.material." + material.id(); }

    static boolean matches(BuildMaterial material, ItemStack stack) {
        TagKey<Item> tag = tag(material);
        return tag != null && !stack.isEmpty() && stack.getItem() instanceof BlockItem && stack.is(tag);
    }

    static boolean matches(BuildMaterial material, BlockState state) {
        if (state.isAir()) return false;
        Item item = state.getBlock().asItem();
        return item != Items.AIR && matches(material, new ItemStack(item));
    }

    static String id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }

    public static BlockState state(ItemStack stack, Direction direction) {
        if (!(stack.getItem() instanceof BlockItem item)) return null;
        BlockState state = item.getBlock().defaultBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, direction);
        return state;
    }

    public static Item free(BuildMaterial material) {
        return switch (material) {
            case STONE -> Items.COBBLESTONE;
            case PLANKS -> Items.OAK_PLANKS;
            case LOG -> Items.OAK_LOG;
            case GLASS -> Items.GLASS;
            case SLAB -> Items.OAK_SLAB;
            case STAIRS -> Items.OAK_STAIRS;
            case FENCE -> Items.OAK_FENCE;
            case GATE -> Items.OAK_FENCE_GATE;
            case WOOL -> Items.WHITE_WOOL;
            case BED -> Items.RED_BED;
            case TORCH -> Items.TORCH;
            case CHEST -> Items.CHEST;
            case CRAFTING_TABLE -> Items.CRAFTING_TABLE;
            case FURNACE -> Items.FURNACE;
            case BOOKSHELF -> Items.BOOKSHELF;
            case HAY -> Items.HAY_BLOCK;
            case CLEAR -> Items.AIR;
        };
    }
}
