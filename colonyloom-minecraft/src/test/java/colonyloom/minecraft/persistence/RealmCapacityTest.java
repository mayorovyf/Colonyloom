package colonyloom.minecraft.persistence;

import colonyloom.core.citizen.CitizenRecord;
import colonyloom.core.colony.*;
import colonyloom.core.config.SimulationLimits;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RealmCapacityTest {
    @Test void saveAndReadFullWorld() {
        var world=new ColonyRegistry(()->{});
        var max=SimulationLimits.development().fullCapacity();
        world.admission().updateLimits(max);
        for (int i=0;i<24;i++) {
            var id=UUID.randomUUID();
            world.addColony(new ColonyRuntime(id,"Village "+i,new Territory("minecraft:overworld",i*96,0,i*96+95,95),
                    id,Map.of(),1,1,false,null,false));
            for (int j=0;j<50;j++) {
                world.addCitizen(new CitizenRecord(UUID.randomUUID(),id,UUID.randomUUID(),1,null,null,null,null,
                        Map.of(),Map.of("food",20),CitizenRecord.Lifecycle.ALIVE,CitizenRecord.Admission.ACTIVE,
                        CitizenRecord.Readiness.UNKNOWN,0,Map.of("food",1200L),new WorldPosition("minecraft:overworld",i*96+j,70,30),1),c->{});
            }
        }
        var tag=RegistryNbt.encode(new CompoundTag(),world.snapshot(),UUID.randomUUID(),Map.of());
        var copy=new ColonyRegistry(()->{});
        copy.admission().updateLimits(max);
        copy.restore(RegistryNbt.decode(tag).snapshot());
        assertEquals(24,copy.colonies().size());
        assertEquals(1200,copy.citizens().size());
        assertThrows(colonyloom.core.scheduler.AdmissionLedger.AdmissionException.class, () ->
                copy.admission().requireCapacity(copy.colonies().getFirst().colonyId(),colonyloom.core.scheduler.AdmissionLedger.Lane.NORMAL,
                Map.of(SimulationLimits.Resource.CITIZENS,1)));
        assertEquals(world.citizens(),copy.citizens());
        assertEquals(world.colonies(),copy.colonies());
    }
}
