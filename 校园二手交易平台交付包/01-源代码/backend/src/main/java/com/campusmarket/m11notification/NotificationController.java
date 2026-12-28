package com.campusmarket.m11notification;

import com.campusmarket.common.ApiResponse;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService notifications;
    public NotificationController(NotificationService notifications) { this.notifications = notifications; }

    @GetMapping
    public ApiResponse<NotificationViews.Page> list(@RequestParam(required = false) Long beforeId,
                                                     @RequestParam(defaultValue = "30") int limit) {
        return ApiResponse.ok(notifications.list(beforeId, limit));
    }

    @PutMapping("/{id}/read")
    public ApiResponse<Void> read(@PathVariable long id) {
        notifications.read(id);
        return ApiResponse.ok(null);
    }

    @PutMapping("/read-all")
    public ApiResponse<Integer> readAll() { return ApiResponse.ok(notifications.readAll()); }
}
