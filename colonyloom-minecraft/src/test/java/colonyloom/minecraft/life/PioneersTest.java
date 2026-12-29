package colonyloom.minecraft.life;
import org.junit.jupiter.api.Test;
import net.minecraft.nbt.CompoundTag;
import colonyloom.core.life.content.Sex;
import static org.junit.jupiter.api.Assertions.*;

final class PioneersTest {
    @Test void retryAndReloadPreserveOrder() {
        CompoundTag tag=new CompoundTag();
        assertFalse(Pioneers.pending(tag));
        tag.putInt("pioneers",3);
        Pioneers.advance(tag,1200,false);
        assertEquals(1300,tag.getLong("nextPioneer"));
        long time=1300;
        for (Sex expected:new Sex[]{Sex.MALE,Sex.FEMALE,Sex.MALE}) {
            tag=tag.copy();
            assertTrue(Pioneers.pending(tag));
            assertEquals(expected,Pioneers.sex(tag.getInt("arrived")));
            Pioneers.advance(tag,time,true);
            time+=1200;
            assertEquals(time,tag.getLong("nextPioneer"));
        }
        assertFalse(Pioneers.pending(tag));
    }
}
