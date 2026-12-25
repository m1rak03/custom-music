package ru.custommusic.client;
import java.util.Locale;
/** Pure seconds / MM:SS / HH:MM:SS parsing, with bounded arithmetic. */
final class VideoBookmarkTime{
    static long parse(String input){
        if(input==null||input.length()>20)return -1;String t=input.strip();var parts=t.split(":",-1);
        if(parts.length>3)return -1;long seconds=0;
        try{for(int i=0;i<parts.length;i++){
            if(!parts[i].matches("[0-9]{1,9}"))return -1;long v=Long.parseLong(parts[i]);
            if(i>0&&v>59)return -1;seconds=Math.addExact(Math.multiplyExact(seconds,60),v);
        }long ms=Math.multiplyExact(seconds,1000);return ms<=PersonalMediaCollections.MAX_POSITION?ms:-1;}
        catch(ArithmeticException|NumberFormatException invalid){return -1;}
    }
    static String format(long ms){long s=ms/1000;return String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60);}
    private VideoBookmarkTime(){}
}
