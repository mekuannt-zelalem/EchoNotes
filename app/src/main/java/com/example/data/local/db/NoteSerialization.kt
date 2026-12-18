package com.example.data.local.db

import com.example.domain.model.ActionItem
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

data class ActionItemJson(
    val id: String,
    val title: String,
    val isCompleted: Boolean,
    val dueDate: String? = null
)

/**
 * Shared JSON codec for Room columns that store structured note fields. Used by both
 * the repository and the sync worker so a round-trip never drops action items.
 */
object NoteSerialization {

    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    private val actionItemListType =
        Types.newParameterizedType(List::class.java, ActionItemJson::class.java)
    private val actionItemAdapter = moshi.adapter<List<ActionItemJson>>(actionItemListType)

    private val stringListType = Types.newParameterizedType(List::class.java, String::class.java)
    private val stringListAdapter = moshi.adapter<List<String>>(stringListType)

    fun encodeActionItems(items: List<ActionItem>): String {
        val json = items.map { ActionItemJson(it.id, it.title, it.isCompleted, it.dueDate) }
        return actionItemAdapter.toJson(json)
    }

    fun decodeActionItems(json: String): List<ActionItem> {
        if (json.isBlank()) return emptyList()
        return try {
            actionItemAdapter.fromJson(json)?.map {
                ActionItem(
                    id = it.id,
                    title = it.title,
                    isCompleted = it.isCompleted,
                    dueDate = it.dueDate
                )
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeTakeaways(takeaways: List<String>): String = stringListAdapter.toJson(takeaways)

    fun decodeTakeaways(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return try {
            stringListAdapter.fromJson(json) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
