package com.edifika.notification.interfaces.rest;

import com.edifika.notification.application.internal.commandservices.NotificationCommandServiceImpl;
import com.edifika.notification.application.internal.queryservices.NotificationQueryServiceImpl;
import com.edifika.notification.domain.model.entities.NotificationEntity;
import com.edifika.notification.domain.model.valueobjects.NotificationStatus;
import com.edifika.notification.domain.services.DeviceTokenQueryService;
import com.edifika.notification.domain.services.FirebaseNotificationGateway;
import com.edifika.notification.infrastructure.persistence.jpa.repositories.JpaNotificationRepository;
import com.edifika.notification.interfaces.rest.resources.CreateNotificationResource;
import com.edifika.notification.interfaces.rest.resources.NotificationResource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.lang.reflect.Field;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Campos opcionales type/unitId/read, GET /me?since y PUT /{id}/read (solo el destinatario). */
class MyNotificationsTest {
    private final Map<Long, NotificationEntity> db = new LinkedHashMap<>();
    private JpaNotificationRepository repo;
    private NotificationController controller;
    private FirebaseNotificationGateway firebase;

    @BeforeEach
    void setUp() {
        repo = mock(JpaNotificationRepository.class);
        when(repo.save(any())).thenAnswer(i -> {
            NotificationEntity e = i.getArgument(0);
            if (e.getId() == null) { set(e, "id", (long) db.size() + 1); set(e, "createdAt", new Date()); }
            db.put(e.getId(), e);
            return e;
        });
        when(repo.findById(any())).thenAnswer(i -> Optional.ofNullable(db.get((Long) i.getArgument(0))));
        var tokens = mock(DeviceTokenQueryService.class);
        when(tokens.getTokenByUserId(any())).thenReturn(Optional.empty());
        firebase = mock(FirebaseNotificationGateway.class);
        controller = new NotificationController(new NotificationCommandServiceImpl(repo, tokens, firebase), new NotificationQueryServiceImpl(repo));
    }

    private static void set(Object o, String f, Object v) {
        try {
            Field field = o.getClass().getSuperclass().getDeclaredField(f);
            field.setAccessible(true);
            field.set(o, v);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static Authentication user(long id, String role) {
        var a = new UsernamePasswordAuthenticationToken("u" + id, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        a.setDetails(id);
        return a;
    }

    @Test
    void createWithTypeAndUnitExposesThemAndReadFalse() {
        var r = controller.createNotification(new CreateNotificationResource(7L, "Aviso de pago vencido", "Debes S/ 425", "debt_reminder", 1L)).getBody();
        assertNotNull(r);
        assertEquals("DEBT_REMINDER", r.type());
        assertEquals(1L, r.unitId());
        assertFalse(r.read());
        assertEquals(NotificationStatus.UNREAD, r.status());
    }

    @Test
    void createWithoutTypeKeepsOldBehaviour() {
        var r = controller.createNotification(new CreateNotificationResource(7L, "Corte de agua", "Mañana de 9 a 12")).getBody();
        assertNotNull(r);
        assertNull(r.type());
        assertNull(r.unitId());
        assertFalse(r.read());
    }

    @Test
    @SuppressWarnings("unchecked")
    void meReturnsOwnNotificationsAndSinceFilters() {
        var e = new NotificationEntity(7L, "Hola", "x", NotificationStatus.UNREAD, "DEBT_REMINDER", 1L);
        set(e, "id", 1L);
        set(e, "createdAt", new Date());
        when(repo.findTop100ByUserIdOrderByCreatedAtDescIdDesc(7L)).thenReturn(List.of(e));
        when(repo.findTop100ByUserIdAndCreatedAtAfterOrderByCreatedAtDescIdDesc(eq(7L), any())).thenReturn(List.of());

        var all = (List<NotificationResource>) controller.getMyNotifications(null, user(7, "OWNER")).getBody();
        assertEquals(1, all.size());
        assertEquals("DEBT_REMINDER", all.get(0).type());

        var none = (List<NotificationResource>) controller.getMyNotifications("2026-12-02T21:00:00Z", user(7, "OWNER")).getBody();
        assertTrue(none.isEmpty());
        verify(repo).findTop100ByUserIdAndCreatedAtAfterOrderByCreatedAtDescIdDesc(7L,
                Date.from(java.time.Instant.parse("2026-12-02T21:00:00Z")));
        // sin zona = UTC
        controller.getMyNotifications("2026-12-02T21:00:00", user(7, "OWNER"));
        verify(repo, times(2)).findTop100ByUserIdAndCreatedAtAfterOrderByCreatedAtDescIdDesc(7L,
                Date.from(java.time.Instant.parse("2026-12-02T21:00:00Z")));
    }

    @Test
    void meWithInvalidSinceIs400() {
        assertEquals(400, controller.getMyNotifications("ayer", user(7, "OWNER")).getStatusCode().value());
    }

    @Test
    void putReadOnlyForTheRecipient() {
        var created = controller.createNotification(new CreateNotificationResource(7L, "Recordatorio de pago", "x")).getBody();
        assertNotNull(created);
        long id = created.id();

        assertEquals(403, controller.markMyNotificationAsRead(id, user(8, "OWNER")).getStatusCode().value());
        assertEquals(403, controller.markMyNotificationAsRead(id, user(2, "ADMIN")).getStatusCode().value(), "ni el admin");
        assertEquals(NotificationStatus.UNREAD, db.get(id).getStatus());

        var ok = controller.markMyNotificationAsRead(id, user(7, "OWNER"));
        assertEquals(200, ok.getStatusCode().value());
        assertTrue(ok.getBody().read());
        assertEquals(NotificationStatus.READ, db.get(id).getStatus());

        assertEquals(404, controller.markMyNotificationAsRead(999L, user(7, "OWNER")).getStatusCode().value());
    }
}
