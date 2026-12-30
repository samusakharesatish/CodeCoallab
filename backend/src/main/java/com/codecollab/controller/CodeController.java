package com.codecollab.controller;

import com.codecollab.model.CodeMessage;
import com.codecollab.model.Room;
import com.codecollab.repository.RoomRepository;
import com.codecollab.service.RedisService;

import jakarta.annotation.PreDestroy;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.Date;
import java.util.Optional;
import java.util.concurrent.*;

@Controller
public class CodeController {

    private final SimpMessagingTemplate messagingTemplate;
    private final RoomRepository roomRepo;
    private final RedisService redisService;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final ConcurrentHashMap<String, ScheduledFuture<?>> pendingSaves = new ConcurrentHashMap<>();

    public CodeController(SimpMessagingTemplate messagingTemplate, RoomRepository roomRepo, RedisService redisService) {
        this.messagingTemplate = messagingTemplate;
        this.roomRepo = roomRepo;
        this.redisService = redisService;
    }

    @PreDestroy
    public void shutdown() {
        scheduler.shutdownNow();
    }

    @MessageMapping("/code")
    public void sendCode(CodeMessage message, Principal principal) {
        if (message == null || message.getRoomId() == null) return;

        String roomId = message.getRoomId();
        String code = message.getCode() != null ? message.getCode() : "";

        // Ensure room exists before persisting or broadcasting
        Optional<Room> roomOpt = roomRepo.findByRoomId(roomId);
        if (roomOpt.isEmpty()) {
            return;
        }

        // 💾 1. Instant Cache to Redis (room:{roomId}:code)
        redisService.cacheRoomCode(roomId, code);

        // 💾 2. Debounced Persist to MongoDB (2s) to avoid write-storm on every keystroke
        ScheduledFuture<?> prev = pendingSaves.get(roomId);
        if (prev != null) {
            prev.cancel(false);
        }
        ScheduledFuture<?> next = scheduler.schedule(() -> {
            try {
                roomRepo.findByRoomId(roomId).ifPresent(room -> {
                    String latestCode = redisService.getCachedRoomCode(roomId);
                    room.setCode(latestCode != null ? latestCode : code);
                    room.setUpdatedAt(new Date());
                    roomRepo.save(room);
                });
            } catch (Exception e) {
                System.err.println("⚠️ Failed to persist code for room " + roomId + ": " + e.getMessage());
            } finally {
                pendingSaves.remove(roomId);
            }
        }, 2, TimeUnit.SECONDS);
        pendingSaves.put(roomId, next);

        // Verify sender
        if (principal != null) {
            message.setUserId(principal.getName());
        }

        // 📡 3. Broadcast to all users in room
        messagingTemplate.convertAndSend(
                "/topic/code/" + roomId,
                message
        );
    }
}
