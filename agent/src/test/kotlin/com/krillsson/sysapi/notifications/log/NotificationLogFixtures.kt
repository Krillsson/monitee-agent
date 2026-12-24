package com.krillsson.sysapi.notifications.log

import com.krillsson.sysapi.config.NotificationsConfiguration
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.notifications.inMemoryKeyValueRepository
import io.mockk.every
import io.mockk.mockk
import jakarta.persistence.EntityManager
import org.flywaydb.core.Flyway
import org.hibernate.SessionFactory
import org.hibernate.cfg.Configuration
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory
import java.nio.file.Path
import java.time.Clock

fun recordingNotificationLogRepository(rows: MutableList<NotificationLogEntryEntity>): NotificationLogRepository {
    val repository = mockk<NotificationLogRepository>()
    every { repository.save(any<NotificationLogEntryEntity>()) } answers {
        firstArg<NotificationLogEntryEntity>().also { rows += it }
    }
    return repository
}

fun notificationLog(
    repository: NotificationLogRepository,
    clock: Clock,
    config: NotificationsConfiguration.LogConfiguration = NotificationsConfiguration.LogConfiguration(),
    store: MutableMap<String, String> = mutableMapOf()
): NotificationLog {
    val configFile = mockk<YAMLConfigFile> {
        every { notifications } returns NotificationsConfiguration(log = config)
    }
    val log = NotificationLog(repository, inMemoryKeyValueRepository(store), configFile, clock)
    log.start()
    return log
}

class NotificationLogDatabase(directory: Path) : AutoCloseable {

    private val url = "jdbc:sqlite:${directory.resolve("database.sqlite")}"

    private val sessionFactory: SessionFactory
    private val entityManager: EntityManager

    val repository: NotificationLogRepository

    init {
        Flyway.configure()
            .dataSource(url, null, null)
            .locations("classpath:db/migration")
            .load()
            .migrate()
        sessionFactory = Configuration()
            .addAnnotatedClass(NotificationLogEntryEntity::class.java)
            .setProperty("hibernate.connection.url", url)
            .setProperty("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect")
            .setProperty(
                "hibernate.physical_naming_strategy",
                "org.hibernate.boot.model.naming.PhysicalNamingStrategyStandardImpl"
            )
            .buildSessionFactory()
        entityManager = sessionFactory.createEntityManager()
        repository = JpaRepositoryFactory(entityManager).getRepository(NotificationLogRepository::class.java)
    }

    fun <T> transaction(block: () -> T): T {
        entityManager.transaction.begin()
        val result = block()
        entityManager.transaction.commit()
        entityManager.clear()
        return result
    }

    override fun close() {
        entityManager.close()
        sessionFactory.close()
    }
}
