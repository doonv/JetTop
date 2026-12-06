package doonv.jettop

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

sealed interface NotificationDestination {
    val channel: Channel

    data class Message(val id: String?) : NotificationDestination {
        override val channel = Channel.Messages
    }

    data class Event(val eventCode: Int, val date: String, val hour: Int) :
        NotificationDestination {
        override val channel = Channel.Events
    }

    data class Unknown(val url: String) : NotificationDestination {
        override val channel = Channel.Other

        fun redactedUrl(): String {
            val httpUrl = url.toHttpUrlOrNull() ?: return url.substringBefore('?')
            val builder = httpUrl.newBuilder().fragment(null)
            for (name in httpUrl.queryParameterNames) {
                val values = httpUrl.queryParameterValues(name)
                builder.removeAllQueryParameters(name)
                for (value in values) {
                    val masked = if (value == null || value.length <= KEEP_MAX_LENGTH) value
                    else "X".repeat(value.length)
                    builder.addQueryParameter(name, masked)
                }
            }
            return builder.build().toString()
        }

        private companion object {
            const val KEEP_MAX_LENGTH = 2
        }
    }

    companion object {
        fun parse(url: String): NotificationDestination {
            val unknown = Unknown(url)
            val httpUrl = url.toHttpUrlOrNull() ?: return unknown

            return when (httpUrl.pathSegments.filter { it.isNotBlank() }.map { it.lowercase() }) {
                listOf("messages") -> Message(httpUrl.queryParameter("msgId"))
                listOf("student_card", "4") -> Event(
                    eventCode = httpUrl.queryParameter("eventCode")?.toIntOrNull()
                        ?: return unknown,
                    date = httpUrl.queryParameter("date") ?: return unknown,
                    hour = httpUrl.queryParameter("hour")?.toIntOrNull() ?: return unknown
                )

                else -> unknown
            }
        }
    }
}
