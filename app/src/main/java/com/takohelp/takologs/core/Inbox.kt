package com.takohelp.takologs.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class InboxItem(val id: String, val title: String, val body: String, val date: Long, val kind: String, val read: Boolean = false) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("body", body).put("date", date).put("kind", kind).put("read", read)

    companion object {
        fun from(o: JSONObject): InboxItem? = InboxItem(o.str("id") ?: return null, o.str("title") ?: "", o.str("body") ?: "", o.optLong("date"), o.str("kind") ?: "", o.optBoolean("read"))
    }
}

/** Notifications déjà envoyées par l'app (200 au plus), gardées sur ce téléphone. */
class InboxStore(context: Context) {
    private val file = File(context.filesDir, "inbox.json")
    private val _items = MutableStateFlow(runCatching { JSONArray(file.readText()).mapObjects { InboxItem.from(it) } }.getOrDefault(emptyList()))
    val items: StateFlow<List<InboxItem>> = _items
    private val _unread = MutableStateFlow(_items.value.count { !it.read })
    val unread: StateFlow<Int> = _unread

    @Synchronized
    private fun set(list: List<InboxItem>) {
        _items.value = list
        _unread.value = list.count { !it.read }
        runCatching { file.writeText(JSONArray().also { a -> list.forEach { a.put(it.toJson()) } }.toString()) }
    }

    fun add(item: InboxItem) { if (_items.value.none { it.id == item.id }) set((listOf(item) + _items.value).take(200)) }
    fun markAllRead() { if (_unread.value > 0) set(_items.value.map { it.copy(read = true) }) }
    fun remove(id: String) = set(_items.value.filterNot { it.id == id })
    fun clear() = set(emptyList())
}
