package com.musicfusion.app.player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class ShortClipLogicTest {
 @Test fun promptClipDetected() {
  assertTrue(ShortClipLogic.isPromptClip(229_000, 12_000))
  assertFalse(ShortClipLogic.isPromptClip(229_000, 225_000))
  assertFalse(ShortClipLogic.isPromptClip(60_000, 12_000))
  assertFalse(ShortClipLogic.isPromptClip(null, 12_000))
  assertFalse(ShortClipLogic.isPromptClip(229_000, -1))
 }
}
