package com.miseru.starblades.client;

/**
 * Describes why the integrated blade Geo model is being rendered.
 *
 * DEFAULT:
 *   - held while sheathed: sword + saya
 *   - held while drawn: BladeGeoRenderer hides the saya
 *   - reserve weapon on the back: sword + saya
 *
 * SHEATH_ONLY:
 *   - empty saya displayed on the belt
 *
 * The context is scoped to one synchronous ItemRenderer call and is always restored.
 */
public final class BladeRenderContext {
    public enum Purpose {
        DEFAULT,
        SHEATH_ONLY, BACK, SPECIAL_EMPTY, SPECIAL_LOADED
    }

    private static final ThreadLocal<Purpose> CURRENT =
            ThreadLocal.withInitial(() -> Purpose.DEFAULT);

    public record ReplayPose(int phase,float tick,long eventId){}
    private static final ThreadLocal<ReplayPose> REPLAY=new ThreadLocal<>();
    public static ReplayPose replayPose(){return REPLAY.get();}
    public static void replay(int phase,float tick,long eventId,Runnable render){
        ReplayPose previous=REPLAY.get();REPLAY.set(new ReplayPose(phase,tick,eventId));
        try{render.run();}finally{if(previous==null)REPLAY.remove();else REPLAY.set(previous);}
    }
    private BladeRenderContext() {}

    public static Purpose current() {
        return CURRENT.get();
    }

    public static void run(Purpose purpose, Runnable render) {
        Purpose previous = CURRENT.get();
        CURRENT.set(purpose);
        try {
            render.run();
        } finally {
            if (previous == Purpose.DEFAULT) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }
}
