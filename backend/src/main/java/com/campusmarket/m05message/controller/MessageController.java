package com.campusmarket.m05message.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m05message.dto.MessageViews.*;
import com.campusmarket.m05message.dto.MessageViews.Thread;
import com.campusmarket.m05message.service.MessageService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/conversations")
public class MessageController {
    public record Create(@Positive long itemId) {}
    public record Send(@NotNull String content) {
        @com.fasterxml.jackson.annotation.JsonAnySetter
        public void unknown(String name,Object value) { if("msgType".equals(name) || "msg_type".equals(name)) throw new IllegalArgumentException("Message type is server controlled"); }
    }
    public record Read(@Positive long messageId) {}
    private final MessageService messages;
    public MessageController(MessageService messages) { this.messages=messages; }
    @PostMapping public ApiResponse<Thread> create(@Valid @RequestBody Create request) { return ApiResponse.ok(messages.create(request.itemId())); }
    @GetMapping public ApiResponse<Threads> list(@RequestParam(required=false) Long beforeId,@RequestParam(defaultValue="30") int limit) { return ApiResponse.ok(messages.list(beforeId,limit)); }
    @PostMapping("/{id}/messages") public ApiResponse<Message> send(@PathVariable long id,@Valid @RequestBody Send request) { return ApiResponse.ok(messages.send(id,request.content())); }
    @GetMapping("/{id}/messages") public ApiResponse<History> history(@PathVariable long id,@RequestParam(required=false) Long beforeId,@RequestParam(required=false) Long afterId,@RequestParam(defaultValue="30") int limit) { return ApiResponse.ok(messages.history(id,beforeId,afterId,limit)); }
    @PostMapping("/{id}/read") public ApiResponse<Void> read(@PathVariable long id,@Valid @RequestBody Read request) { messages.read(id,request.messageId()); return ApiResponse.ok(null); }
}
