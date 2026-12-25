package ru.custommusic.client;

/** Shared logical geometry for the seven-value preview with persistent-action confirmation footer. */
record SettingsBackupLayout(int x,int width,int height) {
    static final int MIN_WIDTH=430,MIN_HEIGHT=350,ROW_Y=160,ROW_GAP=15,ROWS=7;
    static SettingsBackupLayout of(UiViewport viewport){
        int w=Math.min(540,viewport.width()-24);
        return new SettingsBackupLayout((viewport.width()-w)/2,w,viewport.height());
    }
    int row(int index){return ROW_Y+ROW_GAP*index;}
    int confirmY(){return height-32;}
    int targetX(){return x+width-52;}
    int currentX(){return x+width-118;}
    int labelWidth(){return width-167;}
}
