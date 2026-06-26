package com.urbanlink.controller;

import com.urbanlink.agent.UrbanLinkAgent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")   // Restrict to your frontend domain in production
public class ChatController {

    private final UrbanLinkAgent agent;

    /**
     * POST /api/chat/message
     * Sends a message to the AI agent and gets a response.
     */
    @PostMapping("/message")
    public ResponseEntity<ChatResponse> sendMessage(@Valid @RequestBody ChatRequest request) {
        // Generate a session ID if the client didn't provide one
        String sessionId = (request.sessionId() != null && !request.sessionId().isBlank())
                ? request.sessionId()
                : UUID.randomUUID().toString();

        String reply = agent.chat(sessionId, request.message());

        return ResponseEntity.ok(new ChatResponse(sessionId, reply));
    }

    /**
     * POST /api/chat/start
     * Creates a new session and sends the initial greeting.
     */
    @PostMapping("/start")
    public ResponseEntity<ChatResponse> startConversation() {
        String sessionId = UUID.randomUUID().toString();
        String greeting = agent.chat(sessionId, "Hello");
        return ResponseEntity.ok(new ChatResponse(sessionId, greeting));
    }



    public record ChatRequest(
            String sessionId,

            @NotBlank(message = "Message cannot be empty")
            @Size(max = 2000, message = "Message too long")
            String message
    ) {}

    public record ChatResponse(
            String sessionId,
            String reply
    ) {}
}
