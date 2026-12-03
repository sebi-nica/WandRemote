package com.example.wandremote.desktop.input

import com.example.wandremote.shared.MouseButton
import java.awt.MouseInfo
import java.awt.Robot
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.event.KeyEvent
import java.awt.event.InputEvent
import kotlin.math.roundToInt

/** Thin wrapper over [Robot]; open so tests can substitute a fake. */
open class InputController {
    private val robot by lazy { Robot().apply { autoDelay = 0 } }

    open fun moveBy(dx: Int, dy: Int) {
        val p = MouseInfo.getPointerInfo().location
        robot.mouseMove(p.x + dx, p.y + dy)
    }

    open fun press(button: MouseButton) = robot.mousePress(mask(button))

    open fun release(button: MouseButton) = robot.mouseRelease(mask(button))

    open fun scroll(notches: Float) = robot.mouseWheel(notches.roundToInt())

    open fun keyPress(keyCode: Int) = robot.keyPress(keyCode)

    open fun keyRelease(keyCode: Int) = robot.keyRelease(keyCode)

    /** Horizontal scroll (> 0 = right): Robot has no horizontal wheel, so Shift + wheel is used. */
    open fun scrollHorizontal(notches: Int) {
        robot.keyPress(KeyEvent.VK_SHIFT)
        try {
            robot.mouseWheel(notches)
        } finally {
            robot.keyRelease(KeyEvent.VK_SHIFT)
        }
    }

    /** Touchpad pinch: Ctrl + wheel. [notches] > 0 = zoom in = wheel up (negative Robot wheel). */
    open fun zoomWheel(notches: Int) {
        robot.keyPress(KeyEvent.VK_CONTROL)
        try {
            robot.mouseWheel(-notches)
        } finally {
            robot.keyRelease(KeyEvent.VK_CONTROL)
        }
    }

    /** Types [text] by pasting it through the clipboard (works for any language); restores plain-text clipboards. */
    open fun typeText(text: String) {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        val previous = runCatching {
            if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                clipboard.getData(DataFlavor.stringFlavor) as? String
            } else null
        }.getOrNull()
        clipboard.setContents(StringSelection(text), null)
        Thread.sleep(40)
        robot.keyPress(KeyEvent.VK_CONTROL)
        try {
            robot.keyPress(KeyEvent.VK_V)
            robot.keyRelease(KeyEvent.VK_V)
        } finally {
            robot.keyRelease(KeyEvent.VK_CONTROL)
        }
        // Restored on this same (typing) thread, after the target app has read the paste: a second message
        // waits for it, so it can't capture the first message as the "previous" clipboard.
        if (previous != null) {
            Thread.sleep(400)
            runCatching { clipboard.setContents(StringSelection(previous), null) }
        }
    }

    private fun mask(button: MouseButton): Int = when (button) {
        MouseButton.LEFT -> InputEvent.BUTTON1_DOWN_MASK
        MouseButton.RIGHT -> InputEvent.BUTTON3_DOWN_MASK
        MouseButton.MIDDLE -> InputEvent.BUTTON2_DOWN_MASK
    }
}
