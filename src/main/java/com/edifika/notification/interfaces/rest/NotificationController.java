package com.edifika.notification.interfaces.rest;

import com.edifika.notification.domain.services.NotificationCommandService;
import com.edifika.notification.domain.services.NotificationQueryService;
import com.edifika.notification.interfaces.rest.resources.CreateNotificationResource;
import com.edifika.notification.interfaces.rest.resources.NotificationResource;
import com.edifika.notification.interfaces.rest.transform.NotificationResourceFromEntityAssembler;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationCommandService notificationCommandService;
    private final NotificationQueryService notificationQueryService;

    public NotificationController(NotificationCommandService notificationCommandService,
                                  NotificationQueryService notificationQueryService) {
        this.notificationCommandService = notificationCommandService;
        this.notificationQueryService = notificationQueryService;
    }

    @PostMapping
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<NotificationResource> createNotification(@RequestBody CreateNotificationResource resource) {
        var notification = notificationCommandService.createNotification(
                resource.userId(),
                resource.title(),
                resource.content(),
                resource.type(),
                resource.unitId()
        );
        NotificationResource response = NotificationResourceFromEntityAssembler.toResource(notification);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/user/{userId}")
    @org.springframework.security.access.prepost.PreAuthorize("#userId == authentication.details")
    public ResponseEntity<Page<NotificationResource>> getNotificationsByUser(
            @PathVariable Long userId,
            @org.springdoc.core.annotations.ParameterObject Pageable pageable) {
        Page<NotificationResource> resources = notificationQueryService.getNotificationsByUser(userId, pageable)
                .map(NotificationResourceFromEntityAssembler::toResource);
        return ResponseEntity.ok(resources);
    }

    /**
     * Avisos del usuario autenticado (para el polling de la app). {@code since} en ISO-8601
     * (p. ej. 2026-12-02T21:00:00Z); sin zona se toma como UTC.
     */
    @GetMapping("/me")
    public ResponseEntity<?> getMyNotifications(@RequestParam(required = false) String since,
            org.springframework.security.core.Authentication auth) {
        if (!(auth.getDetails() instanceof Long userId)) return ResponseEntity.status(401).build();
        java.util.Date from = null;
        if (since != null && !since.isBlank()) {
            from = parseInstant(since.trim());
            if (from == null) return ResponseEntity.badRequest()
                    .body(java.util.Map.of("message", "Parametro since invalido: usa ISO-8601, p. ej. 2026-12-02T21:00:00Z"));
        }
        return ResponseEntity.ok(notificationQueryService.getMyNotifications(userId, from).stream()
                .map(NotificationResourceFromEntityAssembler::toResource).toList());
    }

    /** Marca como leida una notificacion propia (solo el destinatario; 404 si no existe, 403 si es de otro). */
    @PutMapping("/{id}/read")
    public ResponseEntity<NotificationResource> markMyNotificationAsRead(@PathVariable Long id,
            org.springframework.security.core.Authentication auth) {
        var existing = notificationQueryService.getNotificationById(id);
        if (existing.isEmpty()) return ResponseEntity.notFound().build();
        if (!(auth.getDetails() instanceof Long userId) || !userId.equals(existing.get().getUserId()))
            return ResponseEntity.status(403).build();
        return notificationCommandService.markAsReadByOwner(id, userId)
                .map(n -> ResponseEntity.ok(NotificationResourceFromEntityAssembler.toResource(n)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    static java.util.Date parseInstant(String s) {
        try { return java.util.Date.from(java.time.OffsetDateTime.parse(s).toInstant()); } catch (java.time.format.DateTimeParseException ignored) { }
        try { return java.util.Date.from(java.time.LocalDateTime.parse(s).toInstant(java.time.ZoneOffset.UTC)); } catch (java.time.format.DateTimeParseException ignored) { }
        return null;
    }

    @GetMapping("/{id}")
    public ResponseEntity<NotificationResource> getNotificationById(@PathVariable Long id,
            org.springframework.security.core.Authentication auth) {
        return notificationQueryService.getNotificationById(id)
                .filter(n -> canAccess(auth, n.getUserId()))
                .map(notification -> {
                    NotificationResource resource = NotificationResourceFromEntityAssembler.toResource(notification);
                    return ResponseEntity.ok(resource);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<NotificationResource> markNotificationAsRead(@PathVariable Long id,
            org.springframework.security.core.Authentication auth) {
        var existing = notificationQueryService.getNotificationById(id);
        if (existing.isEmpty()) return ResponseEntity.notFound().build();
        if (!canAccess(auth, existing.get().getUserId())) return ResponseEntity.status(403).build();
        var updatedNotification = notificationCommandService.markAsRead(id);
        NotificationResource response = NotificationResourceFromEntityAssembler.toResource(updatedNotification);
        return ResponseEntity.ok(response);
    }

    private static boolean canAccess(org.springframework.security.core.Authentication auth, Long ownerId) {
        return auth.getAuthorities().stream().anyMatch(g -> g.getAuthority().equals("ROLE_ADMIN"))
                || (auth.getDetails() instanceof Long id && id.equals(ownerId));
    }
}
