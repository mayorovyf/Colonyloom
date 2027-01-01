package colonyloom.gameplay.life.ai;

import java.util.EnumMap;
import java.util.UUID;
import colonyloom.core.colony.WorldPosition;

/** Single-threaded, one bounded mailbox per colony. Identical requests coalesce. */
public final class ColonyBus {
    public enum Topic { LOGS, PLANKS, GUARD, FOOD, TOOLS }
    public record Message(Topic topic,UUID sender,WorldPosition position,long expires,UUID assignee,long lease) {}
    private final EnumMap<Topic,Message> requests=new EnumMap<>(Topic.class);
    private long revision;
    public long revision(){return revision;}
    public Message read(Topic topic,long now) {
        var entry=requests.get(topic);
        if (entry==null) return null;
        if (entry.expires()<=now) {requests.remove(topic);revision++;return null;}
        return entry;
    }
    public void send(Topic topic,UUID sender,WorldPosition at,long now) {
        var old=read(topic,now);
        if (old!=null) {
            if (old.sender().equals(sender) && old.expires()-now<180)
                requests.put(topic,new Message(topic,sender,at,now+600,old.assignee(),old.lease()));
            return;
        }
        requests.put(topic,new Message(topic,sender,at,now+600,null,0));
        revision++;
    }
    public boolean claim(Topic topic,UUID worker,long now) {
        var job=read(topic,now);
        if (job==null || worker.equals(job.sender())) return false;
        if (job.assignee()!=null && !worker.equals(job.assignee()) && job.lease()>now) return false;
        if (!worker.equals(job.assignee())) revision++;
        requests.put(topic,new Message(topic,job.sender(),job.position(),job.expires(),worker,now+200));
        return true;
    }
    public boolean finish(Topic topic,UUID worker,long now) {
        var job=read(topic,now);
        if (job==null || !worker.equals(job.assignee()) || now>=job.lease()) return false;
        requests.remove(topic);
        revision++;
        return true;
    }
}
