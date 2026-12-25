package ru.custommusic;
import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
final class HeadphoneFinishTest {
 @Test void onlyOneExplicitChangeConsumesOneFinish(){
  assertTrue(HeadphoneFinish.canChange(1,1,HeadphoneFinish.Style.STANDARD,HeadphoneFinish.Style.SHOWER_HEAD));
  assertTrue(HeadphoneFinish.canChange(1,64,HeadphoneFinish.Style.SHOWER_HEAD,HeadphoneFinish.Style.STANDARD));
  assertFalse(HeadphoneFinish.canChange(1,1,HeadphoneFinish.Style.SHOWER_HEAD,HeadphoneFinish.Style.SHOWER_HEAD));
  assertFalse(HeadphoneFinish.canChange(2,1,HeadphoneFinish.Style.STANDARD,HeadphoneFinish.Style.SHOWER_HEAD));
  assertFalse(HeadphoneFinish.canChange(1,0,HeadphoneFinish.Style.STANDARD,HeadphoneFinish.Style.SHOWER_HEAD));
  assertFalse(HeadphoneFinish.canChange(0,1,HeadphoneFinish.Style.STANDARD,HeadphoneFinish.Style.SHOWER_HEAD));
 }
 @Test void onlyActualAttributedSkinIsRecognized(){
  assertEquals(HeadphoneFinish.Style.STANDARD,HeadphoneFinish.read("unknown"));
  assertEquals(HeadphoneFinish.Style.STANDARD,HeadphoneFinish.read(""));
  assertEquals(HeadphoneFinish.Style.SHOWER_HEAD,HeadphoneFinish.read("shower_head"));
  assertNull(HeadphoneFinish.Style.STANDARD.author());
  assertEquals("Autsvig",HeadphoneFinish.Style.SHOWER_HEAD.author());
 }
}
