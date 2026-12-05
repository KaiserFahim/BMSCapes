package net.bms.capes;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

public final class BackTransportTest {
    static int checks;
    static void check(boolean value){checks++;if(!value)throw new AssertionError("Back transport check "+checks);}
    public static void main(String[] args) throws Exception {
        UUID owner=UUID.randomUUID(),observer=UUID.randomUUID(),stranger=UUID.randomUUID();
        var state=new BackTransport();state.register(101,1);
        check(state.size()==1);check(state.wearer(101)==1);check(state.wearer(999)==null);
        check(!state.spawned(owner,999));check(!state.suppress(owner,101));
        check(!state.mountSent(owner,101)); // Cannot suppress before the spawn was sent.
        check(state.spawned(owner,101)); // Spawn can precede publishing desired viewers.
        check(!state.ready(owner,101));check(!state.mountSent(owner,101));
        var viewers=new HashSet<>(Set.of(owner,observer));state.viewers(101,viewers);viewers.clear();
        check(state.ready(owner,101));check(!state.ready(observer,101));check(!state.suppress(owner,101));
        check(state.mountSent(owner,101));check(state.suppress(owner,101));
        check(!state.suppress(observer,101));check(!state.suppress(stranger,101));
        check(!state.suppress(owner,1));check(!state.suppress(owner,999)); // Wearer/other entities never matched.
        check(state.counts(101).equals(new BackTransport.Counts(2,1,1)));
        check(!state.spawned(null,101));check(!state.mountSent(null,101));check(!state.suppress(null,101));
        state.spawned(observer,101);state.mountSent(observer,101);
        check(state.counts(101).equals(new BackTransport.Counts(2,2,2)));
        // Hide/destroy immediately stops suppression. A respawn must receive a
        // fresh mount before world-position packets may be filtered again.
        state.destroyed(owner,101);check(!state.ready(owner,101));check(!state.suppress(owner,101));
        check(!state.mountSent(owner,101));check(state.suppress(observer,101));
        state.spawned(owner,101);check(!state.suppress(owner,101));
        state.mountSent(owner,101);check(state.suppress(owner,101));
        state.spawned(owner,101);check(!state.suppress(owner,101)); // Re-spawn resets an old MOUNTED state.
        state.mountSent(owner,101);
        state.viewers(101,Set.of(observer));check(!state.suppress(owner,101));check(state.suppress(observer,101));
        state.viewers(101,Set.of(owner,observer));check(!state.ready(owner,101));
        check(state.ready(observer,101));
        state.register(202,2);state.viewers(202,Set.of(owner));state.spawned(owner,202);state.mountSent(owner,202);
        check(state.suppress(owner,202));check(!state.suppress(observer,202));
        state.quit(observer);check(!state.suppress(observer,101));check(!state.ready(observer,101));
        check(state.suppress(owner,202));
        state.remove(202);check(!state.suppress(owner,202));check(state.size()==1);
        state.register(202,3);state.viewers(202,Set.of(owner));check(!state.ready(owner,202));
        check(!state.mountSent(owner,202));check(state.wearer(202)==3);
        state.spawned(owner,202);state.mountSent(owner,202);state.register(202,4);
        check(!state.suppress(owner,202));check(state.counts(202).equals(new BackTransport.Counts(0,0,0)));
        boolean rejected=false;try{state.register(1,1);}catch(IllegalArgumentException expected){rejected=true;}check(rejected);
        // Asynchronous spawn/despawn callbacks may race viewer changes. They
        // must not suppress unrelated entity/player movement or throw on cleanup.
        AtomicReference<Throwable> failure=new AtomicReference<>();
        Thread callbacks=new Thread(()->{
            try {for(int i=0;i<1000;i++){state.spawned(owner,101);state.mountSent(owner,101);state.destroyed(owner,101);}}
            catch(Throwable problem){failure.set(problem);}
        });
        callbacks.start();
        for(int i=0;i<1000;i++) {
            state.viewers(101,i%2==0?Set.of(owner):Set.of(observer));
            check(!state.suppress(owner,1));check(!state.suppress(stranger,101));
        }
        callbacks.join();check(failure.get()==null);
        state.clear();check(state.size()==0);check(!state.ready(owner,101));check(!state.suppress(owner,101));
        // A posture/anchor change must not add interpolation to the inverse
        // passenger-height adjustment, which previously smeared for one tick.
        var local=WingPose.local(1.8f,false,false,WingPose.ORIGINAL);
        var a=BackPose.orient(local,0);var b=BackPose.orient(local,5);
        check(BackPose.transitionTicks(a,b,1,true)==0);
        check(BackPose.transitionTicks(a,b,1,false)==1);
        check(BackPose.transitionTicks(a,b,3,true)==0);
        check(BackPose.transitionTicks(a,b,0,true)==0);
        System.out.println("BackTransportTest: "+checks+" checks passed");
    }
}
