package com.edifika.notification.domain.services;

import com.edifika.notification.domain.model.aggregates.Notification;

public interface NotificationCommandService {
    default Notification createNotification(Long userId, String title, String content) {
        return createNotification(userId, title, content, null, null);
    }

    /** {@code type} y {@code unitId} son opcionales (null = aviso generico, como antes). */
    Notification createNotification(Long userId, String title, String content, String type, Long unitId);

    Notification markAsRead(Long id);

    /** Marca como leida solo si la notificacion es del usuario. Vacio si no existe o es de otro. */
    java.util.Optional<Notification> markAsReadByOwner(Long id, Long userId);
}

