package ru.custommusic;
/** Only roles supported by the real decoded stereo layout are exposed. Surround requires a new backend. */
public enum AudioChannelRole {
 MIX,LEFT,RIGHT;
 public short sample(short left,short right){return switch(this){case LEFT->left;case RIGHT->right;case MIX->(short)(((int)left+right)/2);};}
 public static AudioChannelRole read(int value){return values()[Math.clamp(value,0,values().length-1)];}
}
