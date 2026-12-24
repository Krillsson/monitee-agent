package com.krillsson.sysapi.notifications.log

import com.krillsson.sysapi.notifications.NotificationEventType
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
interface NotificationLogRepository : JpaRepository<NotificationLogEntryEntity, Long> {

    @Query(
        """
        select e from NotificationLogEntryEntity e
        where e.sequence > :after and e.sequence < :before and e.timestamp >= :since and e.kind in :kinds
        order by e.sequence asc
        """
    )
    fun findOldestFirst(
        @Param("after") after: Long,
        @Param("before") before: Long,
        @Param("since") since: Instant,
        @Param("kinds") kinds: Collection<NotificationEventType>,
        pageable: Pageable
    ): List<NotificationLogEntryEntity>

    @Query(
        """
        select e from NotificationLogEntryEntity e
        where e.sequence > :after and e.sequence < :before and e.timestamp >= :since and e.kind in :kinds
        order by e.sequence desc
        """
    )
    fun findNewestFirst(
        @Param("after") after: Long,
        @Param("before") before: Long,
        @Param("since") since: Instant,
        @Param("kinds") kinds: Collection<NotificationEventType>,
        pageable: Pageable
    ): List<NotificationLogEntryEntity>

    @Query("select e from NotificationLogEntryEntity e order by e.sequence desc")
    fun findNewest(pageable: Pageable): List<NotificationLogEntryEntity>

    @Query(value = "SELECT seq FROM sqlite_sequence WHERE name = 'NotificationLogEntryEntity'", nativeQuery = true)
    fun latestSequence(): Long?

    @Modifying
    @Query("delete from NotificationLogEntryEntity e where e.timestamp < :before")
    fun deleteOlderThan(@Param("before") before: Instant): Int

    @Modifying
    @Query("delete from NotificationLogEntryEntity e where e.sequence <= :sequence")
    fun deleteUpTo(@Param("sequence") sequence: Long): Int
}
