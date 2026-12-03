package com.example.wandremote.desktop.input

import com.example.wandremote.desktop.AppState
import com.example.wandremote.shared.MouseButton
import com.example.wandremote.shared.Packet
import com.example.wandremote.shared.RemoteKey
import com.example.wandremote.shared.RemoteMode
import com.example.wandremote.desktop.ControlMode
import java.awt.event.KeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import javax.swing.SwingUtilities
import kotlin.test.assertTrue

class PacketHandlerTest {
    private class FakeSource(override val label: String = "Bluetooth") : PacketSource {
        val replies = mutableListOf<Packet>()
        override fun reply(packet: Packet) { replies += packet }
    }

    private class FakeInput : InputController() {
        val log = mutableListOf<String>()
        override fun moveBy(dx: Int, dy: Int) { log += "move $dx $dy" }
        override fun scroll(notches: Float) { log += "scroll $notches" }
        override fun press(button: MouseButton) { log += "press $button" }
        override fun release(button: MouseButton) { log += "release $button" }
        override fun keyPress(keyCode: Int) { log += "keyPress $keyCode" }
        override fun keyRelease(keyCode: Int) { log += "keyRelease $keyCode" }
        override fun scrollHorizontal(notches: Int) { log += "hscroll $notches" }
        override fun zoomWheel(notches: Int) { log += "zoomWheel $notches" }
        override fun typeText(text: String) { synchronized(typed) { typed += text } }
        val typed = mutableListOf<String>()
    }

    private fun handler(input: InputController) = PacketHandler(AppState(), input)

    @Test
    fun pingIsAnsweredOnTheSameSource() {
        val a = FakeSource()
        val b = FakeSource()
        val h = handler(FakeInput())
        h.handle(Packet.Ping(1234L), a)
        assertEquals(listOf<Packet>(Packet.Pong(1234L)), a.replies)
        assertTrue(b.replies.isEmpty())
        h.reset()
    }

    @Test
    fun helloIsAnsweredWithScreenInfoOnTheSameSource() {
        val a = FakeSource()
        val b = FakeSource()
        val h = handler(FakeInput())
        h.handle(Packet.Hello("Phone"), a)
        val info = a.replies.single() as Packet.ScreenInfo
        assertTrue(info.widthPx > 0 && info.heightPx > 0)
        assertTrue(b.replies.isEmpty())
        h.reset()
    }

    @Test
    fun nonFiniteValuesAreIgnoredAndDoNotBreakLaterPackets() {
        val input = FakeInput()
        val h = handler(input)
        val src = FakeSource()
        h.handle(Packet.Move(Float.NaN, 0f), src)
        h.handle(Packet.Move(Float.POSITIVE_INFINITY, 0f), src)
        h.handle(Packet.Scroll(0f, Float.POSITIVE_INFINITY), src)
        h.handle(Packet.Move(3f, 2f), src)
        h.handle(Packet.Scroll(0f, 1f), src)
        assertEquals(listOf("move 3 2", "scroll 1.0"), input.log)
        h.reset()
    }

    @Test
    fun anOldBluetoothStreamClosingDoesNotDisconnectThePhoneOnWifi() {
        val input = FakeInput()
        val h = handler(input)
        val bluetooth = FakeSource("Bluetooth")
        val wifi = FakeSource("192.168.1.5")
        h.handle(Packet.Button(MouseButton.LEFT, true), bluetooth)
        h.handle(Packet.Button(MouseButton.LEFT, true), wifi)
        h.disconnected(bluetooth) // the phone moved to Wi-Fi: its left button stays held
        assertEquals(listOf("press LEFT", "press LEFT"), input.log)
        h.disconnected(wifi)
        assertEquals("release LEFT", input.log.last())
        h.reset()
    }

    @Test
    fun disconnectReleasesHeldButtons() {
        val input = FakeInput()
        val src = FakeSource()
        val h = handler(input)
        h.handle(Packet.Button(MouseButton.LEFT, true), src)
        h.disconnected(src)
        assertEquals(listOf("press LEFT", "release LEFT"), input.log)
        h.reset()
    }

    @Test
    fun speedSettingsAreClamped() {
        val state = AppState()
        state.zoomSpeed = 10f
        assertEquals(3f, state.zoomSpeed)
    }

    @Test
    fun orientationUpdatesStateInPointerMode() {
        val state = AppState()
        val h = PacketHandler(state, FakeInput())
        h.handle(Packet.Orientation(0f, 1f, 0f, 0f), FakeSource())
        SwingUtilities.invokeAndWait {}
        assertEquals(listOf(0f, 1f, 0f, 0f), state.orientation.toList())
        h.reset()
    }

    @Test
    fun disconnectResetsOrientationAndZoom() {
        val state = AppState()
        val src = FakeSource()
        val h = PacketHandler(state, FakeInput())
        h.handle(Packet.SetMode(RemoteMode.THREE_D), src)
        SwingUtilities.invokeAndWait {}
        h.handle(Packet.Orientation(0f, 1f, 0f, 0f), src)
        h.handle(Packet.Zoom(5f), src)
        SwingUtilities.invokeAndWait {}
        assertTrue(state.zoom > 1f)
        h.disconnected(src)
        SwingUtilities.invokeAndWait {}
        assertEquals(listOf(1f, 0f, 0f, 0f), state.orientation.toList())
        assertEquals(1f, state.zoom)
        h.reset()
    }

    private fun typedSoon(input: FakeInput, n: Int): List<String> {
        val end = System.currentTimeMillis() + 2000
        while (System.currentTimeMillis() < end && synchronized(input.typed) { input.typed.size } < n) Thread.sleep(10)
        Thread.sleep(50)
        return synchronized(input.typed) { input.typed.toList() }
    }

    @Test
    fun textPartsInOrderAreTypedOnce() {
        val input = FakeInput()
        val src = FakeSource()
        val state = AppState()
        val h = PacketHandler(state, input)
        h.handle(Packet.Text(7, 0, 2, "Salut "), src)
        h.handle(Packet.Text(7, 1, 2, "lume ăîșț"), src)
        assertEquals(listOf("Salut lume ăîșț"), typedSoon(input, 1))
        SwingUtilities.invokeAndWait {}
        assertEquals("Salut lume ăîșț", state.lastTypedText)
        h.reset()
    }

    @Test
    fun textPartsOutOfOrderWithDuplicate() {
        val input = FakeInput()
        val src = FakeSource()
        val h = handler(input)
        h.handle(Packet.Text(1, 1, 3, "b"), src)
        h.handle(Packet.Text(1, 1, 3, "b"), src)
        h.handle(Packet.Text(1, 2, 3, "c"), src)
        h.handle(Packet.Text(1, 0, 3, "a"), src)
        assertEquals(listOf("abc"), typedSoon(input, 1))
        h.reset()
    }

    @Test
    fun incompleteTextIsNeverTyped() {
        val input = FakeInput()
        val h = handler(input)
        h.handle(Packet.Text(2, 0, 2, "x"), FakeSource())
        assertTrue(typedSoon(input, 1).isEmpty())
        h.reset()
    }

    @Test
    fun horizontalScrollAccumulates() {
        val input = FakeInput()
        val src = FakeSource()
        val h = handler(input)
        h.handle(Packet.Scroll(0.6f, 0f), src)
        assertTrue(input.log.none { it.startsWith("hscroll") })
        h.handle(Packet.Scroll(0.6f, 0f), src)
        assertEquals(listOf("hscroll 1"), input.log)
        h.handle(Packet.Scroll(-2f, 0f), src)
        assertEquals(listOf("hscroll 1", "hscroll -1"), input.log)
        h.reset()
    }

    @Test
    fun zoomInPointerModeUsesWheelAndAccumulates() {
        val input = FakeInput()
        val state = AppState()
        val src = FakeSource()
        val h = PacketHandler(state, input)
        h.handle(Packet.Zoom(0.5f), src)
        assertTrue(input.log.isEmpty())
        h.handle(Packet.Zoom(0.7f), src)
        assertEquals(listOf("zoomWheel 1"), input.log)
        SwingUtilities.invokeAndWait {}
        assertEquals(1f, state.zoom)
        h.reset()
    }

    @Test
    fun zoomIn3dModeZoomsViewer() {
        val input = FakeInput()
        val state = AppState()
        val src = FakeSource()
        val h = PacketHandler(state, input)
        h.handle(Packet.SetMode(RemoteMode.THREE_D), src)
        SwingUtilities.invokeAndWait {}
        assertEquals(ControlMode.THREE_D, state.mode)
        h.handle(Packet.Zoom(3f), src)
        SwingUtilities.invokeAndWait {}
        assertTrue(state.zoom > 1f)
        assertTrue(input.log.isEmpty())
        h.reset()
    }

    @Test
    fun newKeysAreMappedAndModifiersReleasedOnDisconnect() {
        val input = FakeInput()
        val src = FakeSource()
        val h = handler(input)
        h.handle(Packet.Key(RemoteKey.WIN, true), src)
        h.handle(Packet.Key(RemoteKey.TAB, true), src)
        h.handle(Packet.Key(RemoteKey.TAB, false), src)
        h.handle(Packet.Key(RemoteKey.ALT, true), src)
        h.disconnected(src)
        assertEquals(
            listOf(
                "keyPress ${KeyEvent.VK_WINDOWS}",
                "keyPress ${KeyEvent.VK_TAB}",
                "keyRelease ${KeyEvent.VK_TAB}",
                "keyPress ${KeyEvent.VK_ALT}",
            ),
            input.log.take(4),
        )
        assertEquals(
            setOf("keyRelease ${KeyEvent.VK_WINDOWS}", "keyRelease ${KeyEvent.VK_ALT}"),
            input.log.drop(4).toSet(),
        )
        h.reset()
    }
}
