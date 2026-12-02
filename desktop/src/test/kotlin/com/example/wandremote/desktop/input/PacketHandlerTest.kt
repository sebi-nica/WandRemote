package com.example.wandremote.desktop.input

import com.example.wandremote.desktop.AppState
import com.example.wandremote.shared.MouseButton
import com.example.wandremote.shared.Packet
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
        override fun press(button: MouseButton) { log += "press $button" }
        override fun release(button: MouseButton) { log += "release $button" }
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
}
