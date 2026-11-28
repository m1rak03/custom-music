package ru.custommusic;
/** Physical screen sizes in blocks; models and renderer share these exact dimensions. */
public enum DisplayType {
 OLD("old_tv",1,1), CHANNELS("old_tv_channels",1,1), SMALL("small_tv",1,0.625), MEDIUM("medium_tv",1.75,1.0625), LARGE("large_tv",2.75,1.625), MONITOR("large_monitor",2.25,1.125);
 public final String id;public final double width,height;
 DisplayType(String id,double w,double h){this.id=id;width=w;height=h;}
 public static DisplayType of(net.minecraft.world.level.block.state.BlockState s){return s.getBlock() instanceof DisplayBlock b?b.type:SMALL;}
}
