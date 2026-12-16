package app.homeworkwidget.core

import kotlinx.serialization.Serializable

/** One assignment, quiz or exam. Times are Unix seconds, as Moodle sends them. */
@Serializable
data class Item(
    val id: String,
    val modname: String,
    val kind: String,
    val title: String,
    val course: String,
    val courseName: String,
    val dueAt: Long?,
    val status: String,
    val url: String,
)

@Serializable
data class Snapshot(val fetchedAt: Long, val items: List<Item>, val errors: List<String> = emptyList())
