package colonyloom.minecraft.outfit.client;

import colonyloom.core.outfit.*;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResidentModelTest {
    private static class Capture implements VertexConsumer {
        final List<Float> values = new ArrayList<>();
        private Capture put(float... numbers) {
            for (float number : numbers) values.add(number);
            return this;
        }
        public VertexConsumer addVertex(float x,float y,float z) { return put(x,y,z); }
        public VertexConsumer setColor(int r,int g,int b,int a) { return put(r,g,b,a); }
        public VertexConsumer setUv(float u,float v) { return put(u,v); }
        public VertexConsumer setUv1(int u,int v) { return put(u,v); }
        public VertexConsumer setUv2(int u,int v) { return put(u,v); }
        public VertexConsumer setNormal(float x,float y,float z) { return put(x,y,z); }
    }

    @Test void batchOnlyOrdinaryDistantWorldModels() {
        assertTrue(CrowdRender.eligible(256, false, true));
        assertFalse(CrowdRender.eligible(255, false, true));
        assertFalse(CrowdRender.eligible(400, true, true));
        assertFalse(CrowdRender.eligible(400, false, false));
    }

    @Test void visiblePartsMatchVanilla() { compare(false); }
    @Test void youngPartsMatchVanilla() { compare(true); }

    private void compare(boolean young) {
        var mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
        var original = new HumanoidModel<LivingEntity>(mesh.getRoot().bake(64,64));
        var port = new ResidentModel<LivingEntity>(mesh.getRoot().bake(64,64));
        var expected = new Capture();
        var actual = new Capture();
        for (var model : List.of(original,port)) {
            model.young = young;
            model.rightLeg.visible = false;
            model.leftArm.xRot = 0.65f;
            model.head.yRot = -0.5f;
            var stack = new PoseStack();
            model.renderToBuffer(stack, model == port ? actual : expected, 0xD00070, 0x60001, 0xFFBB3377);
            assertTrue(stack.clear());
        }
        assertEquals(6*24*16, expected.values.size());
        assertEquals(expected.values.size(),actual.values.size());
        for (int i=0;i<actual.values.size();i++)
            assertEquals(expected.values.get(i),actual.values.get(i),0.00001f,"component " + i);
    }

    @Test void sleevePreservesPivotTextureAndLighting() {
        var model = new ResidentModel<LivingEntity>(HumanoidModel.createMesh(CubeDeformation.NONE,0).getRoot().bake(64,64));
        model.young = false;
        float[] vertices = {-5,2,0,0,0, -4,2,0,1,0, -4,3,0,1,1, -5,3,0,0,1};
        var q = new OutfitQuad(OutfitPart.RIGHT_ARM,0,vertices,0,0,1);
        var bones = OutfitDraw.bake(Map.of(q.part(),List.of(q)));
        var out = new Capture();
        var stack = new PoseStack();
        OutfitDraw.draw(stack,out,model,bones,null,0xD00070,0x60001,-1);
        assertTrue(stack.clear());
        assertEquals(64,out.values.size());
        for (int i=0;i<4;i++) {
            assertEquals(List.of(q.x(i)/16,q.y(i)/16,0f,255f,255f,255f,255f,q.u(i),q.v(i),
                    1f,6f,112f,208f,0f,0f,1f),out.values.subList(i*16,i*16+16));
        }
    }
}
