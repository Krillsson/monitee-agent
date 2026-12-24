CREATE TABLE NotificationLogEntryEntity
(
    sequence          INTEGER PRIMARY KEY AUTOINCREMENT,
    timestamp         datetime     NOT NULL,
    kind              VARCHAR(255) NOT NULL,
    delivery          VARCHAR(255) NOT NULL,
    suppressionReason VARCHAR(255) NULL,
    channels          TEXT         NOT NULL,
    title             TEXT         NOT NULL,
    message           TEXT         NOT NULL,
    eventId           char(36)     NULL,
    monitorId         char(36)     NULL,
    monitorType       VARCHAR(255) NULL,
    monitoredItemId   TEXT         NULL,
    monitoredItemName TEXT         NULL,
    severity          VARCHAR(255) NULL,
    value             DOUBLE       NULL,
    startValue        DOUBLE       NULL,
    threshold         DOUBLE       NULL,
    startTime         datetime     NULL,
    endTime           datetime     NULL,
    containerId       TEXT         NULL,
    containerName     TEXT         NULL,
    imageRef          TEXT         NULL,
    currentVersion    TEXT         NULL,
    newVersion        TEXT         NULL,
    containerNames    TEXT         NULL,
    eventIds          TEXT         NULL
);

CREATE INDEX IF NOT EXISTS NotificationLogEntryByTimestamp ON NotificationLogEntryEntity (timestamp);
