package colonyloom.minecraft.outfit.client;

import colonyloom.core.outfit.OutfitPart;
import colonyloom.core.outfit.OutfitQuad;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import java.util.EnumMap;
import dev.elifian.chaoslib.common.cache.object.*;
import dev.elifian.chaoslib.common.util.GeoImmediateRenderer;
import net.minecraft.core.Direction;
import org.joml.Vector3d;

final class OutfitDraw {
    private OutfitDraw() {}

    // One static mesh per moving part and texture. The pose comes from the current resident.
    static Map<OutfitPart, BakedGeoModel> bake(Map<OutfitPart, List<OutfitQuad>> groups) {
        var result = new EnumMap<OutfitPart, BakedGeoModel>(OutfitPart.class);
        groups.forEach((part, faces) -> {
            GeoBone bone = new GeoBone(null, part.name(), 0, 0, 0, 0, 0, 0);
            GeoQuad[] quads = new GeoQuad[faces.size()];
            for (int n = 0; n < faces.size(); n++) {
                OutfitQuad q = faces.get(n);
                GeoVertex[] vertices = new GeoVertex[4];
                for (int i = 0; i < 4; i++) {
                    vertices[i] = new GeoVertex((q.x(i) - part.pivotX()) / 16F,
                            (q.y(i) - part.pivotY()) / 16F, (q.z(i) - part.pivotZ()) / 16F, q.u(i), q.v(i));
                }
                quads[n] = new GeoQuad(vertices, q.normalX(), q.normalY(), q.normalZ(),
                        Direction.getNearest(q.normalX(), q.normalY(), q.normalZ()));
            }
            bone.getCubes().add(new GeoCube(quads, new Vector3d(), new Vector3d(), new Vector3d(), 0, false));
            result.put(part, new BakedGeoModel(List.of(bone),
                    new dev.elifian.chaoslib.common.loading.json.raw.ModelProperties(1, 1, true)));
        });
        return Map.copyOf(result);
    }

    static void draw(PoseStack stack, VertexConsumer consumer, HumanoidModel<?> model,
                     Map<OutfitPart, BakedGeoModel> bones, net.minecraft.resources.ResourceLocation texture, int light, int overlay, int color) {
        for (var entry : bones.entrySet()) {
            stack.pushPose();
            try {
                if (model.young) ResidentModel.scaleYoung(stack, entry.getKey() == OutfitPart.HEAD);
                part(model, entry.getKey()).translateAndRotate(stack);
                if (model instanceof ResidentModel<?> resident && resident.crowdTexture != null
                        && CrowdRender.submit(stack, entry.getValue(), texture, light, overlay, color)) continue;
                GeoImmediateRenderer.renderModel(entry.getValue(), stack, consumer, light, overlay, Integer.rotateLeft(color, 8));
            } finally {
                stack.popPose();
            }
        }
    }

    static ModelPart part(HumanoidModel<?> model, OutfitPart part) {
        return switch (part) {
            case HEAD -> model.head;
            case BODY -> model.body;
            case RIGHT_ARM -> model.rightArm;
            case LEFT_ARM -> model.leftArm;
            case RIGHT_LEG -> model.rightLeg;
            case LEFT_LEG -> model.leftLeg;
        };
    }
}
