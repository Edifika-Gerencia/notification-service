package com.edifika.notification.interfaces.rest.resources;

/** {@code type} y {@code unitId} son opcionales: sin ellos el aviso se crea como antes. */
public record CreateNotificationResource(
        Long userId,
        String title,
        String content,
        String type,
        Long unitId
) {
    public CreateNotificationResource(Long userId, String title, String content) {
        this(userId, title, content, null, null);
    }
}
