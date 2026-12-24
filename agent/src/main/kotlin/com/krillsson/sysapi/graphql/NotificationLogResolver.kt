package com.krillsson.sysapi.graphql

import com.krillsson.sysapi.graphql.domain.NotificationLogEntry
import com.krillsson.sysapi.graphql.domain.asNotificationLogEntry
import com.krillsson.sysapi.notifications.NotificationEventType
import com.krillsson.sysapi.notifications.log.NotificationLog
import com.krillsson.sysapi.notifications.log.NotificationLogPage
import com.krillsson.sysapi.notifications.log.NotificationLogQuery
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.graphql.data.method.annotation.SchemaMapping
import org.springframework.stereotype.Controller
import java.time.Instant

@Controller
class NotificationLogResolver(private val notificationLog: NotificationLog) {

    @QueryMapping
    fun notificationLog(
        @Argument after: Long?,
        @Argument before: Long?,
        @Argument since: Instant?,
        @Argument kinds: List<NotificationEventType>?,
        @Argument limit: Int?
    ): NotificationLogPage {
        return notificationLog.page(
            NotificationLogQuery(
                after = after,
                before = before,
                since = since,
                kinds = kinds,
                limit = limit ?: NotificationLog.DEFAULT_LIMIT
            )
        )
    }

    @SchemaMapping(typeName = "NotificationLogPage", field = "entries")
    fun entries(page: NotificationLogPage): List<NotificationLogEntry> {
        return page.entries.map { it.asNotificationLogEntry() }
    }
}
