package net.bms.capes;
import java.util.*;

/** Merge only this plugin's decorative riders, preserving real passengers. */
final class AttachmentPassengers {
    private AttachmentPassengers() {}
    static List<Integer> merge(List<Integer> baseline,Set<Integer> registered,Collection<Integer> ready) {
        var result=new LinkedHashSet<Integer>();
        for(int id:baseline)if(!registered.contains(id))result.add(id);
        ready.stream().sorted().forEach(result::add);
        return List.copyOf(result);
    }
}
