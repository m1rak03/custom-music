package ru.custommusic.client;
/** Aspect-fit without cropping or stretching the film. */
public final class VideoFit {
 public record Size(double width,double height){}
 public static Size fit(double w,double h,int mode,double source){if(mode!=0){double selected=switch(mode){case 1->16d/9;case 2->21d/9;case 3->4d/3;case 4->9d/16;default->16d/9;};if(w/h>selected)w=h*selected;else h=w/selected;}if(!Double.isFinite(source)||source<=0)source=16d/9;if(w/h>source)w=h*source;else h=w/source;return new Size(w,h);}
}
