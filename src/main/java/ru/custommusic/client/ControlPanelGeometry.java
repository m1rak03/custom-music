package ru.custommusic.client;

/** Geometry shared by rendering and pointer input; inventory menus retain vanilla geometry. */
record ControlPanelGeometry(float scale,int left,int top) {
 static ControlPanelGeometry fit(int w,int h,int pw,int ph,int percent,boolean hasSlots){
   if(hasSlots)return new ControlPanelGeometry(1,(w-pw)/2,(h-ph)/2);
   var v=UiViewport.fit(w,h,pw,ph,percent);
   return new ControlPanelGeometry(v.scale(),(v.width()-pw)/2,(v.height()-ph)/2);
 }
 /** Explicit opt-in for mod-owned inventory layouts whose vanilla slot coordinates are transformed together with input. */
 static ControlPanelGeometry fitNative(int w,int h,int pw,int ph,int percent){
   return fit(w,h,pw,ph,percent,false);
 }
 double logical(double pixel){return pixel/scale;}
 static int keyboardRow(int current,int visible,int step){
   if(visible<1)return -1;
   if(current<0||current>=visible)return step<0?visible-1:0;
   return Math.clamp(current+Integer.signum(step),0,visible-1);
 }
 static int row(UiViewport v,double pixelX,double pixelY,int visible){
   double x=v.logical(pixelX),y=v.logical(pixelY)-76;
   if(x<8||x>=v.width()-8||y<0||y>=22.0*visible||y%22>=20)return -1;
   return (int)(y/22);
 }
}
