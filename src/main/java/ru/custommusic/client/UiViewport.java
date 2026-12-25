package ru.custommusic.client;

/** A native menu's logical GUI viewport. Requested enlargement never cuts off its minimum layout.
 * Render and hit testing use the same transform; the Minecraft GUI scale is not modified. */
record UiViewport(float scale, int width, int height) {
    static UiViewport fit(int width, int height, int minimumWidth, int minimumHeight, int requestedPercent) {
        if(minimumWidth<1||minimumHeight<1)throw new IllegalArgumentException("Invalid minimum viewport");
        width=Math.max(1,width);height=Math.max(1,height);
        float scale=Math.min(UiScaleDraft.normalize(requestedPercent)/100f,
            Math.min(width/(float)minimumWidth,height/(float)minimumHeight));
        return new UiViewport(scale,Math.max(minimumWidth,(int)(width/scale)),Math.max(minimumHeight,(int)(height/scale)));
    }
    double logical(double pixel){return pixel/scale;}
    int percent(){return Math.max(1,Math.round(100*scale));}
    int rows(int top,int footer,int spacing,int rowHeight,int max){
        return Math.max(1,Math.min(max,1+(height-footer-top-rowHeight)/spacing));
    }
}
