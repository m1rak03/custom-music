package ru.custommusic;
import org.junit.jupiter.api.Test;
import ru.custommusic.media.MediaLink;
import static org.junit.jupiter.api.Assertions.*;
class MediaLinkTest {
 @Test void unwrappingSearchRedirectDoesNotTurnAWebPageIntoVideo() {
  assertEquals("https://www.1tv.ru", MediaLink.unwrap("https://www.google.com/url?sa=i&url=https%3A%2F%2Fwww.1tv.ru&ved=x"));
  assertTrue(MediaLink.likelyPage("https://www.google.com/url?url=https%3A%2F%2Fwww.1tv.ru"));
  assertFalse(MediaLink.likelyPage("https://cdn.example.org/movie.mp4?token=abc"));
 }
 @Test void unrelatedAndUnsafeLinksAreNotRewritten() {
  assertEquals("https://example.org/path",MediaLink.unwrap("https://example.org/path"));
  assertEquals("https://google.com/url?url=file%3A%2F%2F%2Fsecret",MediaLink.unwrap("https://google.com/url?url=file%3A%2F%2F%2Fsecret"));
 }
}
