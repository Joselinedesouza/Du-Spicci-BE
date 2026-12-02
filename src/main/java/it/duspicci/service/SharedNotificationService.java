package it.duspicci.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class SharedNotificationService {
    public record Notification(
            long id, UUID connectionId, String message, Instant createdAt, boolean unread) {}

    public record Inbox(long unreadCount, long latestId, List<Notification> items) {}

    private final JdbcTemplate jdbc;

    public SharedNotificationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Parte della stessa transazione del movimento: nessuna notifica per un salvataggio fallito.
     */
    public void send(UUID userId, UUID connectionId, String message) {
        jdbc.update(
                "insert into shared_notifications(user_id, connection_id, message, created_at)"
                    + " values (?, ?, ?, ?)",
                userId,
                connectionId,
                message,
                java.sql.Timestamp.from(Instant.now()));
    }

    @Transactional(readOnly = true)
    public Inbox inbox(UUID userId) {
        var items =
                jdbc.query(
                        "select id, connection_id, message, created_at, read_at from"
                            + " shared_notifications where user_id = ? order by id desc limit 30",
                        (row, index) ->
                                new Notification(
                                        row.getLong("id"),
                                        row.getObject("connection_id", UUID.class),
                                        row.getString("message"),
                                        row.getTimestamp("created_at").toInstant(),
                                        row.getTimestamp("read_at") == null),
                        userId);
        long latest = items.isEmpty() ? 0 : items.get(0).id();
        long unread =
                jdbc.queryForObject(
                        "select count(*) from shared_notifications where user_id = ? and read_at is"
                            + " null",
                        Long.class,
                        userId);
        return new Inbox(unread, latest, items);
    }

    @Transactional
    public void markRead(UUID userId, long throughId) {
        jdbc.update(
                "update shared_notifications set read_at = ? where user_id = ? and id <= ? and"
                    + " read_at is null",
                java.sql.Timestamp.from(Instant.now()),
                userId,
                throughId);
    }
}
