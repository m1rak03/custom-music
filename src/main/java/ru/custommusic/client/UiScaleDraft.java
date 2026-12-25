package ru.custommusic.client;

/** Transactional local preferences preview; explicit Apply commits, Escape/Cancel discards. */
final class UiScaleDraft {
    static final int DEFAULT=100,MAX=200,STEP=25;
    private int saved,requested;
    UiScaleDraft(int saved){this.saved=this.requested=normalize(saved);}
    static int normalize(int value){return DEFAULT+STEP*Math.round((Math.clamp(value,DEFAULT,MAX)-DEFAULT)/(float)STEP);}
    int saved(){return saved;}
    int requested(){return requested;}
    boolean dirty(){return requested!=saved;}
    void step(int delta){requested=Math.clamp(requested+STEP*Integer.signum(delta),DEFAULT,MAX);}
    void reset(){requested=DEFAULT;}
    void cancel(){requested=saved;}
    void applied(){saved=requested;}
}
