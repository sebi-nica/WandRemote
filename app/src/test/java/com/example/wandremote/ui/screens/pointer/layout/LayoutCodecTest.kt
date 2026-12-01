package com.example.wandremote.ui.screens.pointer.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LayoutCodecTest {
    private fun withHidden(l: PointerLayout) =
        PointerLayout(l.controls.map { if (it.id == ControlId.LASER) it.copy(visible = false) else it })

    @Test
    fun roundTripsDefaultLayoutAndItsMirror() {
        val base = withHidden(DefaultLayouts.rightHanded())
        for (layout in listOf(base, base.mirrored())) {
            val decoded = LayoutCodec.decode(LayoutCodec.encode(layout))
            assertEquals(layout, decoded)
            assertEquals(layout.controls.map { it.id }, decoded!!.controls.map { it.id })
            assertEquals(false, decoded[ControlId.LASER]!!.visible)
        }
    }

    @Test
    fun preservesOrder() {
        val l = DefaultLayouts.rightHanded().toFront(ControlId.KNOB)
        assertEquals(ControlId.KNOB, LayoutCodec.decode(LayoutCodec.encode(l))!!.controls.last().id)
    }

    @Test
    fun rejectsGarbageAndWrongVersion() {
        val good = LayoutCodec.encode(DefaultLayouts.rightHanded())
        assertNotNull(LayoutCodec.decode(good))
        assertNull(LayoutCodec.decode(""))
        assertNull(LayoutCodec.decode("garbage"))
        assertNull(LayoutCodec.decode("1|"))
        assertNull(LayoutCodec.decode("2" + good.substring(1)))
        assertNull(LayoutCodec.decode("1|KNOB,1,C,0.5,0.5"))
        assertNull(LayoutCodec.decode("1|KNOB,1,C,0.5,0.5,0.1,0.2"))
        assertNull(LayoutCodec.decode("1|KNOB,1,X,0.5,0.5,0.1"))
        assertNull(LayoutCodec.decode("1|KNOB,2,C,0.5,0.5,0.1"))
        assertNull(LayoutCodec.decode("1|KNOB,1,C,a,b,c"))
    }

    @Test
    fun rejectsNonFiniteNumbers() {
        assertNull(LayoutCodec.decode("1|KNOB,1,C,NaN,0.5,0.1"))
        assertNull(LayoutCodec.decode("1|KNOB,1,C,0.5,Infinity,0.1"))
        assertNull(LayoutCodec.decode("1|KNOB,1,C,0.5,-Infinity,0.1"))
    }

    @Test
    fun skipsUnknownIdsAndDuplicates() {
        val d = LayoutCodec.decode("1|NOPE,1,C,0.1,0.1,0.1;KNOB,1,C,0.5,0.5,0.1;KNOB,0,C,0.9,0.9,0.2")!!
        assertEquals(1, d.controls.size)
        assertEquals(ControlSpec(ControlId.KNOB, ControlShape.Circle(0.5f, 0.5f, 0.1f)), d.controls[0])
        assertNull(LayoutCodec.decode("1|NOPE,1,C,0.1,0.1,0.1"))
    }
}
