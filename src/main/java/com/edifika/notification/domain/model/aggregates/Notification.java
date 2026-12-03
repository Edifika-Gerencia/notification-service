package com.edifika.notification.domain.model.aggregates;

import com.edifika.notification.domain.model.valueobjects.NotificationStatus;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Date;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Notification {
    private Long id;
    private Long userId;
    private String title;
    private String content;
    private NotificationStatus status;
    private Date createdAt;
    private String type;
    private Long unitId;

    public Notification(Long id, Long userId, String title, String content, NotificationStatus status, Date createdAt) {
        this(id, userId, title, content, status, createdAt, null, null);
    }

    /** Leida = estado READ (el campo {@code read} de la API se deriva de aqui). */
    public boolean isRead() {
        return status == NotificationStatus.READ;
    }
}
