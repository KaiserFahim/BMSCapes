package net.bms.capes;
import java.util.*;

public final class AttachmentPassengersTest {
    static int checks;
    static void check(boolean ok){checks++;if(!ok)throw new AssertionError("Passenger check "+checks);}
    public static void main(String[] args) {
        UUID a=UUID.randomUUID(),b=UUID.randomUUID();
        var transport=new BackTransport();transport.register(41,7);transport.register(42,7);
        transport.viewers(41,Set.of(a,b));transport.viewers(42,Set.of(a));
        transport.spawned(a,41);transport.spawned(a,42);transport.spawned(b,41);
        check(AttachmentPassengers.merge(List.of(90,91),Set.of(41,42),List.of(42,41)).equals(List.of(90,91,41,42)));
        check(transport.mountSent(a,41));check(transport.mountSent(a,42));check(transport.mountSent(b,41));
        check(transport.suppress(a,41) && transport.suppress(a,42) && transport.suppress(b,41));
        check(!transport.suppress(b,42));
        transport.remove(41);
        check(transport.suppress(a,42));
        check(!transport.suppress(a,41));
        check(AttachmentPassengers.merge(List.of(90,91),Set.of(42),List.of(42)).equals(List.of(90,91,42)));
        transport.destroyed(a,42);check(!transport.suppress(a,42));
        transport.spawned(a,42);check(transport.mountSent(a,42));
        transport.quit(a);check(!transport.suppress(a,42));
        Random rng=new Random(2360);
        for(int trial=0;trial<400;trial++) {
            List<Integer> real=new ArrayList<>();for(int i=0;i<rng.nextInt(8);i++)real.add(100+i);
            var baseline=new ArrayList<>(real);baseline.add(41);baseline.add(42);
            Collections.shuffle(baseline,rng);
            var ready=new ArrayList<Integer>();if(rng.nextBoolean())ready.add(41);if(rng.nextBoolean())ready.add(42);
            var merged=AttachmentPassengers.merge(baseline,Set.of(41,42),ready);
            check(new HashSet<>(merged).size()==merged.size());
            check(merged.stream().filter(id->id>=100).toList().equals(baseline.stream().filter(id->id>=100).toList()));
            check(merged.contains(41)==ready.contains(41));check(merged.contains(42)==ready.contains(42));
            check(AttachmentPassengers.merge(merged,Set.of(41,42),ready).equals(merged));
            check(AttachmentPassengers.merge(merged,Set.of(41,42),List.of()).equals(merged.stream().filter(id->id>=100).toList()));
        }
        System.out.println("AttachmentPassengersTest: "+checks+" checks passed");
    }
}
