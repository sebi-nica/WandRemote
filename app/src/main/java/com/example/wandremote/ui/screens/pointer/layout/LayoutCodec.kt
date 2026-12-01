package com.example.wandremote.ui.screens.pointer.layout

/**
 * Compact text form of a [PointerLayout] for storage, e.g. `1|KNOB,1,C,cx,cy,r;LASER,0,R,l,t,r,b,cr;...`:
 * a version, then one entry per control in z-order (id name, visible 1/0, shape tag C / R / S, shape numbers).
 * Pure Kotlin so it runs in JVM unit tests.
 */
object LayoutCodec {
    private const val VERSION = "1"

    fun encode(layout: PointerLayout): String =
        VERSION + "|" + layout.controls.joinToString(";") { spec ->
            val nums = when (val s = spec.shape) {
                is ControlShape.Circle -> "C," + listOf(s.cx, s.cy, s.r).joinToString(",")
                is ControlShape.RoundRect ->
                    "R," + listOf(s.left, s.top, s.right, s.bottom, s.cornerRadius).joinToString(",")
                is ControlShape.RingSector ->
                    "S," + listOf(s.cx, s.cy, s.innerR, s.outerR, s.startDeg, s.sweepDeg).joinToString(",")
            }
            "${spec.id.name},${if (spec.visible) 1 else 0},$nums"
        }

    /** The layout in [text], or null if it is malformed, of another version, or holds no valid control. */
    fun decode(text: String): PointerLayout? {
        val sep = text.indexOf('|')
        if (sep < 0 || text.substring(0, sep) != VERSION) return null
        val controls = ArrayList<ControlSpec>()
        for (entry in text.substring(sep + 1).split(';')) {
            if (entry.isEmpty()) continue
            val parts = entry.split(',')
            if (parts.size < 3) return null
            val id = ControlId.entries.firstOrNull { it.name == parts[0] }
            val visible = when (parts[1]) {
                "1" -> true
                "0" -> false
                else -> return null
            }
            val nums = parts.drop(3).map { it.toFloatOrNull()?.takeIf { v -> v.isFinite() } ?: return null }
            val shape = when (parts[2]) {
                "C" -> if (nums.size == 3) ControlShape.Circle(nums[0], nums[1], nums[2]) else return null
                "R" -> if (nums.size == 5) {
                    ControlShape.RoundRect(nums[0], nums[1], nums[2], nums[3], nums[4])
                } else {
                    return null
                }
                "S" -> if (nums.size == 6) {
                    ControlShape.RingSector(nums[0], nums[1], nums[2], nums[3], nums[4], nums[5])
                } else {
                    return null
                }
                else -> return null
            }
            if (id == null || controls.any { it.id == id }) continue
            controls.add(ControlSpec(id, shape, visible))
        }
        return if (controls.isEmpty()) null else PointerLayout(controls)
    }
}
