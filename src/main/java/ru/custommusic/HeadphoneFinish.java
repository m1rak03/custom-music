package ru.custommusic;
/** Whitelisted cosmetics. Unknown/missing values always look standard, never unlock an author. */
public final class HeadphoneFinish{
 private HeadphoneFinish(){}
 public enum Style{
  STANDARD("",null),SHOWER_HEAD("shower_head","Autsvig");
  private final String key,author;
  Style(String key,String author){this.key=key;this.author=author;}
  public String key(){return key;}public String author(){return author;}
 }
 public static Style read(String raw){return Style.SHOWER_HEAD.key().equals(raw)?Style.SHOWER_HEAD:Style.STANDARD;}
 public static boolean canChange(int headphoneCount,int finishCount,Style from,Style to){return headphoneCount==1&&finishCount>0&&finishCount<=64&&from!=null&&to!=null&&from!=to;}
}
