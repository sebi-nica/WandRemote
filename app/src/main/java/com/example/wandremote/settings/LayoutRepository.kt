package com.example.wandremote.settings

import android.content.Context
import com.example.wandremote.ui.screens.pointer.layout.LayoutCodec
import com.example.wandremote.ui.screens.pointer.layout.PointerLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The user's custom Pointer layout persisted in SharedPreferences; null means "use the default layout". */
class LayoutRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _layout = MutableStateFlow(load())
    val layout: StateFlow<PointerLayout?> = _layout.asStateFlow()

    @Synchronized
    fun save(layout: PointerLayout) {
        prefs.edit().putString(KEY, LayoutCodec.encode(layout)).apply()
        _layout.value = layout
    }

    @Synchronized
    fun clear() {
        prefs.edit().remove(KEY).apply()
        _layout.value = null
    }

    private fun load(): PointerLayout? = prefs.getString(KEY, null)?.let(LayoutCodec::decode)

    private companion object {
        const val FILE = "pointer_layout"
        const val KEY = "layout"
    }
}
