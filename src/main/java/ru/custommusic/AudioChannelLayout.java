package ru.custommusic;
import java.util.List;
/** Decoder contract: channel names are explicit. A stereo decoder never advertises surround. */
public enum AudioChannelLayout {
 MONO(Channel.MONO),STEREO(Channel.FRONT_LEFT,Channel.FRONT_RIGHT),
 SURROUND_5_1(Channel.FRONT_LEFT,Channel.FRONT_RIGHT,Channel.CENTER,Channel.LFE,Channel.SIDE_LEFT,Channel.SIDE_RIGHT),
 SURROUND_7_1(Channel.FRONT_LEFT,Channel.FRONT_RIGHT,Channel.CENTER,Channel.LFE,Channel.SIDE_LEFT,Channel.SIDE_RIGHT,Channel.BACK_LEFT,Channel.BACK_RIGHT);
 public enum Channel {MONO,FRONT_LEFT,FRONT_RIGHT,CENTER,LFE,SIDE_LEFT,SIDE_RIGHT,BACK_LEFT,BACK_RIGHT}
 private final List<Channel> channels;AudioChannelLayout(Channel... values){channels=List.of(values);}public List<Channel> channels(){return channels;}public int index(Channel channel){return channels.indexOf(channel);}
 public boolean canRoute(Channel channel){return channels.contains(channel);}
}
