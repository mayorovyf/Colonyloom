package colonyloom.gameplay.life;

import colonyloom.core.colony.WorldPosition;
import java.util.Objects;

public record Job(String activityId, WorldPosition target) {
    public Job {
        Objects.requireNonNull(activityId, "activityId");
        Objects.requireNonNull(target, "target");
    }
}
