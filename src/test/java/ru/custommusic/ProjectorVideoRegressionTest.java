package ru.custommusic;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Guard against the presentation layer hiding an active computer video. */
class ProjectorVideoRegressionTest {
 @Test void localVideoIsNotSuppressedByPresentation(){
  assertFalse(DesktopPresentation.suppressComputerVideo(false,DesktopPresentation.VIDEO));
  assertTrue(DesktopPresentation.preferVideoPlayer(DesktopPresentation.VIDEO));
  assertFalse(DesktopPresentation.suppressComputerVideo(false,DesktopPresentation.BROWSER));
  assertFalse(DesktopPresentation.suppressComputerVideo(false,-1));
 }
 @Test void nonvideoPresentationHidesOldPlayerButNotSharedBroadcast(){
  for(int app:new int[]{DesktopPresentation.MUSIC,DesktopPresentation.DEVICES,DesktopPresentation.SETTINGS,DesktopPresentation.FILES}){
   assertTrue(DesktopPresentation.suppressComputerVideo(false,app));
   assertFalse(DesktopPresentation.suppressComputerVideo(true,app));
   assertFalse(DesktopPresentation.preferVideoPlayer(app));
  }
 }
}
