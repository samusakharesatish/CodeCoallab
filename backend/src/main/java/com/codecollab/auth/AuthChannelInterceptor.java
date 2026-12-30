package com.codecollab.auth;

import com.codecollab.model.JoinRequest;
import com.codecollab.model.Room;
import com.codecollab.repository.JoinRequestRepository;
import com.codecollab.repository.RoomRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.lang.NonNull;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Optional;

@Component
public class AuthChannelInterceptor implements ChannelInterceptor {

    private final JwtUtil jwtUtil;
    private final RoomRepository roomRepo;
    private final JoinRequestRepository joinRequestRepo;
    private final ObjectMapper objectMapper;

    public AuthChannelInterceptor(JwtUtil jwtUtil,
                                  RoomRepository roomRepo,
                                  JoinRequestRepository joinRequestRepo,
                                  ObjectMapper objectMapper) {
        this.jwtUtil = jwtUtil;
        this.roomRepo = roomRepo;
        this.joinRequestRepo = joinRequestRepo;
        this.objectMapper = objectMapper;
    }

    private boolean isUserAuthorizedForRoom(String email, String roomId) {
        if (email == null || roomId == null || roomId.isBlank()) {
            return false;
        }
        Optional<Room> roomOpt = roomRepo.findByRoomId(roomId);
        if (roomOpt.isEmpty()) {
            return false;
        }
        Room room = roomOpt.get();
        if (email.equals(room.getHostId())) {
            return true;
        }
        JoinRequest jr = joinRequestRepo.findByRoomIdAndUserId(roomId, email);
        return jr != null && "APPROVED".equals(jr.getStatus());
    }

    private String extractRoomIdFromTopic(String destination) {
        if (destination == null || !destination.startsWith("/topic/")) {
            return null;
        }
        String rest = destination.substring("/topic/".length());
        int slashIdx = rest.indexOf('/');
        if (slashIdx == -1 || slashIdx + 1 >= rest.length()) {
            return null;
        }
        return rest.substring(slashIdx + 1);
    }

    private String extractRoomIdFromPayload(Message<?> message) {
        Object payload = message.getPayload();
        if (payload instanceof byte[] bytes) {
            try {
                JsonNode node = objectMapper.readTree(new String(bytes, StandardCharsets.UTF_8));
                if (node.hasNonNull("roomId")) {
                    return node.get("roomId").asText();
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    @Override
    public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {

        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor != null) {
            if (StompCommand.CONNECT.equals(accessor.getCommand())) {

                String authHeader = accessor.getFirstNativeHeader("Authorization");

                if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                    throw new AccessDeniedException("Unauthorized WebSocket connection: Missing token");
                }

                String token = authHeader.substring(7);

                if (!jwtUtil.validateToken(token) || "refresh".equalsIgnoreCase(jwtUtil.extractTokenType(token))) {
                    throw new AccessDeniedException("Unauthorized WebSocket connection: Invalid or expired token");
                }

                String email = jwtUtil.extractEmail(token);
                String username = jwtUtil.extractUsername(token);
                Principal user = () -> email;
                accessor.setUser(user);
                if (accessor.getSessionAttributes() != null) {
                    accessor.getSessionAttributes().put("email", email);
                    accessor.getSessionAttributes().put("username", username != null ? username : email);
                }
            } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
                Principal user = accessor.getUser();
                if (user == null) {
                    throw new AccessDeniedException("Unauthorized: unauthenticated session");
                }
                String roomId = extractRoomIdFromTopic(accessor.getDestination());
                if (roomId != null && !isUserAuthorizedForRoom(user.getName(), roomId)) {
                    throw new AccessDeniedException("Forbidden: not authorized for room " + roomId);
                }
            } else if (StompCommand.SEND.equals(accessor.getCommand())) {
                Principal user = accessor.getUser();
                if (user == null) {
                    throw new AccessDeniedException("Unauthorized: unauthenticated session");
                }
                String dest = accessor.getDestination();
                if (dest != null && dest.startsWith("/app/")) {
                    String roomId = extractRoomIdFromPayload(message);
                    if (roomId != null && !isUserAuthorizedForRoom(user.getName(), roomId)) {
                        throw new AccessDeniedException("Forbidden: not authorized for room " + roomId);
                    }
                }
            }
        }

        return message;
    }
}
