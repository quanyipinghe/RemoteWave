package com.family.remotewave
import org.junit.Assert.*
import org.junit.Test
class PolicyTest {
 @Test fun clipboardOuterWhitespace() { assertEquals("https://example.com/", Urls.clean(" \nhttps://example.com/\r\n")) }
 @Test fun urls() {
  assertEquals("https://example.com/", Urls.clean("example.com"))
  assertEquals("http://192.168.1.2:8080/a?q=1", Urls.clean("http://192.168.1.2:8080/a?q=1"))
  assertEquals("https://example.com/x", Urls.clean("分享 https://example.com/x 很好玩"))
  for (s in listOf("javascript:alert(1)", "file:///a", "https://u:p@example.com", "https://x.com\nfoo", "https://x.com:99999")) assertNull(s, Urls.clean(s))
 }
 @Test fun internationalAndLocalUrls() {
  assertEquals("http://[::1]:8080/", Urls.clean("http://[::1]:8080"))
  assertEquals("https://xn--fsqu00a.xn--0zwm56d/路径?q=中文", Urls.clean("https://例子.测试/路径?q=中文"))
  assertNull(Urls.clean("https://bad_host/"))
  assertNull(Urls.clean("https://example.com:0/"))
  assertNull(Urls.clean("https://" + "x".repeat(8192)))
 }
 @Test fun resetCancelsPendingConfirm() {
  val k=ConfirmPress(); k.down(0);k.reset();assertFalse(k.up(10));assertFalse(k.longPress(900))
 }
 @Test fun confirmDoesNotClickAfterHold() {
  val k = ConfirmPress(); k.down(100); assertTrue(k.longPress(601)); assertFalse(k.up(650))
  k.down(1000); assertTrue(k.up(1100)); assertFalse(k.up(1200))
 }
 @Test fun navigationRejectsEmbeddedLinks() {
  assertFalse(Urls.navigationAllowed("file:///a?url=https://example.com/"))
  assertFalse(Urls.navigationAllowed("javascript:location='https://example.com/'"))
  assertTrue(Urls.navigationAllowed("https://example.com/"))
 }
 @Test fun remoteBoundary() {
  assertEquals(401, remoteStatus("abc", "Bearer wrong", "tv:8080", "tv:8080", "http://tv:8080", 20))
  assertEquals(413, remoteStatus("abc", "Bearer abc", "tv:8080", "tv:8080", "http://tv:8080", 20000))
  assertEquals(403, remoteStatus("abc", "Bearer abc", "tv:8080", "evil", "http://tv:8080", 20))
  assertEquals(403, remoteStatus("abc", "Bearer abc", "tv:8080", "tv:8080", "https://evil", 20))
  assertEquals(200, remoteStatus("abc", "Bearer abc", "tv:8080", "tv:8080", "http://tv:8080", 20))
 }
}
