package colonyloom.minecraft.life;
import colonyloom.core.colony.*;
import colonyloom.core.citizen.CitizenRecord;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WarRulesTest {
    private ColonyRuntime town(int x, UUID owner) {
        return new ColonyRuntime(UUID.randomUUID(),"Town",new Territory("minecraft:overworld",x,0,x+31,31),
                owner,Map.of(UUID.randomUUID(),MemberRank.MANAGER),7,3,false,null,false);
    }

    @Test void capturedSettlementSurvivesRegistryReload() {
        var registry=new ColonyRegistry(()->{});
        var a=town(0,UUID.randomUUID());
        var b=town(96,UUID.randomUUID());
        registry.addColony(a);
        registry.addColony(b);
        var citizen=new CitizenRecord(UUID.randomUUID(),b.colonyId(),UUID.randomUUID(),1,null,null,null,null,
                Map.of(),Map.of("food",20),CitizenRecord.Lifecycle.ALIVE,CitizenRecord.Admission.ACTIVE,
                CitizenRecord.Readiness.UNKNOWN,0,Map.of("food",1200L),new WorldPosition("minecraft:overworld",100,64,5),1);
        registry.addCitizen(citizen,c->{});
        registry.updateColony(WarRules.captured(b,a.ownerId()));
        var copy=new ColonyRegistry(()->{});
        copy.restore(registry.snapshot());
        var restored=copy.colony(b.colonyId());
        assertEquals(MemberRank.OWNER,restored.rank(a.ownerId()));
        assertNull(restored.rank(b.ownerId()));
        assertNull(restored.rank(b.members().keySet().iterator().next()));
        assertEquals(List.of(citizen),copy.citizens(b.colonyId()));
    }

    @Test void peacefulClaimAndConquestLeaveOnePersonalVillage() {
        var registry=new ColonyRegistry(()->{});
        UUID player=UUID.randomUUID();
        var wild=town(0,Frontier.INDEPENDENT);
        var other=town(96,UUID.randomUUID());
        assertTrue(WarRules.independent(wild));
        assertFalse(WarRules.independent(other));
        assertTrue(WarRules.independent(WarRules.captured(other,other.colonyId())));
        registry.addColony(wild);
        registry.addColony(other);
        assertFalse(registry.hasVillage(player));
        var owned=WarRules.captured(wild,player);
        registry.updateColony(owned);
        assertFalse(WarRules.independent(owned));
        assertTrue(registry.hasVillage(player));
        var subject=WarRules.captured(other,WarRules.conquestOwner(owned,false));
        registry.updateColony(subject);
        assertFalse(WarRules.independent(subject));
        assertEquals(owned.colonyId(),subject.ownerId());
        assertEquals(1,registry.colonies().stream().filter(c->player.equals(c.ownerId())).count());
    }

    @Test void uninterruptedControlRequired() {
        int n=0;
        for (int i=0;i<29;i++) n=WarRules.progress(n,true,false);
        assertEquals(29,n);
        assertEquals(0,WarRules.progress(n,true,true));
        assertEquals(0,WarRules.progress(n,false,false));
        assertEquals(30,WarRules.progress(n,true,false));
    }

    @Test void peaceRangeAndSharedOwner() {
        var a=town(0,UUID.randomUUID());
        var b=town(128,UUID.randomUUID());
        assertTrue(WarRules.canFight(a,b,128*128,100,100,0));
        assertFalse(WarRules.canFight(a,b,128*128,100,0,101));
        assertFalse(WarRules.canFight(a,b,321*321,100,0,0));
        assertFalse(WarRules.canFight(a,town(128,a.ownerId()),128*128,100,0,0));
    }

    @Test void conquestChangesRightsButKeepsTerritoryAndPeopleLinked() {
        var a=town(0,UUID.randomUUID());
        var b=town(96,UUID.randomUUID());
        var c=WarRules.captured(b,a.ownerId());
        assertEquals(MemberRank.OWNER,c.rank(a.ownerId()));
        assertNull(c.rank(b.ownerId()));
        assertTrue(c.members().isEmpty());
        assertEquals(b.territory(),c.territory());
        assertEquals(b.colonyId(),c.colonyId());
        assertEquals(4,c.authorityRevision());
        assertEquals(8,c.revision());
        assertThrows(IllegalStateException.class,()->WarRules.captured(c,a.ownerId()));
    }
}
