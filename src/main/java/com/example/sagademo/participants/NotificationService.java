package com.example.sagademo.participants;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class NotificationService {

    public record Notification(String sagaId, String channel, String message, Instant sentAt) {
    }

    private final Map<String, Notification> notifications = new ConcurrentHashMap<>();

    public Notification send(String sagaId) {
        return notifications.computeIfAbsent(sagaId, id -> new Notification(
                id,
                "email",
                "Your trip is confirmed. Tickets are attached.",
                Instant.now()));
    }

    public List<Notification> notifications() {
        return notifications.values().stream()
                .sorted(Comparator.comparing(Notification::sagaId))
                .toList();
    }

    public void clear() {
        notifications.clear();
    }
}
