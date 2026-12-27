package it.capracotta.cams

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ordine e webcam disattivate scelte dall'utente, separatamente per webcam e dirette live. */
object CamLayout {

    enum class Kind { WEBCAMS, LIVE }

    data class Layout(val order: List<String> = emptyList(), val disabled: Set<String> = emptySet())

    private const val PREFS_NAME = "cam_layout"

    private var prefs: SharedPreferences? = null
    private val flows = Kind.entries.associateWith { MutableStateFlow(Layout()) }

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        Kind.entries.forEach { flows.getValue(it).value = read(p, it) }
    }

    fun flow(kind: Kind): StateFlow<Layout> = flows.getValue(kind).asStateFlow()

    /** Elementi nell'ordine scelto dall'utente; quelli senza ordine salvato restano nell'ordine originale. */
    fun <T> ordered(kind: Kind, items: List<T>, id: (T) -> String): List<T> {
        val rank = flows.getValue(kind).value.order.withIndex().associate { it.value to it.index }
        return items.sortedBy { rank[id(it)] ?: Int.MAX_VALUE }
    }

    /** Elementi visibili: ordinati e senza quelli disattivati. */
    fun <T> visible(kind: Kind, items: List<T>, id: (T) -> String): List<T> {
        val disabled = flows.getValue(kind).value.disabled
        return ordered(kind, items, id).filter { id(it) !in disabled }
    }

    fun save(kind: Kind, order: List<String>, disabled: Set<String>) {
        val layout = Layout(order, disabled)
        flows.getValue(kind).value = layout
        prefs?.edit()
            ?.putString(orderKey(kind), order.joinToString(","))
            ?.putStringSet(disabledKey(kind), disabled)
            ?.apply()
    }

    private fun read(p: SharedPreferences, kind: Kind): Layout {
        val order = p.getString(orderKey(kind), "").orEmpty().split(",").filter { it.isNotBlank() }
        val disabled = p.getStringSet(disabledKey(kind), emptySet()).orEmpty().toSet()
        return Layout(order, disabled)
    }

    private fun orderKey(kind: Kind) = "order_${kind.name}"
    private fun disabledKey(kind: Kind) = "disabled_${kind.name}"
}
