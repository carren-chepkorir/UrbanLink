package com.urbanlink.controller;

import com.twilio.security.RequestValidator;
import com.urbanlink.agent.UrbanLinkAgent;
import com.urbanlink.service.WhatsAppRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Receives inbound WhatsApp messages from Twilio and replies via TwiML.
 *
 * Flow:
 *   Customer sends WhatsApp message
 *       → Twilio calls POST /webhook/whatsapp
 *           → We check: is this really Twilio? Is this customer rate-limited?
 *             Have we already processed this exact message? (duplicate check)
 *               → We pass message to UrbanLinkAgent (sessionId = customer's WhatsApp number)
 *                   → Agent replies with TwiML
 *                       → Twilio sends reply back to customer on WhatsApp
 *
 * PRODUCTION HARDENING APPLIED IN THIS VERSION:
 *   1. Rate limiting per phone number (via WhatsAppRateLimiter)
 *   2. Duplicate-message detection (Twilio's MessageSid lets us detect retries)
 *   3. Safe NumMedia parsing (no more uncaught NumberFormatException)
 *   4. Redundant @Value on authToken field removed
 */
@Slf4j
@RestController
@RequestMapping("/webhook")
public class WhatsAppWebhookController {

    private final UrbanLinkAgent agent;
    private final RequestValidator twilioValidator;
    private final WhatsAppRateLimiter rateLimiter;
    private final boolean validateSignature;

    // ── Duplicate-message protection
    // Twilio attaches a unique "MessageSid" to every inbound message. If Twilio
    // doesn't get a timely response from us, it RETRIES the same webhook call
    // with the SAME MessageSid. Without tracking this, a retry could cause us
    // to process — and the AI to potentially act on — the same customer
    // message twice (in the worst case, creating a duplicate order).
    //
    // We remember recently-seen MessageSids for a short window and skip
    // reprocessing anything we've already handled.
    private final Map<String, Long> recentlySeenMessageSids = new ConcurrentHashMap<>();
    private static final long DEDUPLICATION_WINDOW_MS = Duration.ofMinutes(10).toMillis();

    public WhatsAppWebhookController(
            UrbanLinkAgent agent,
            WhatsAppRateLimiter rateLimiter,
            @Value("${twilio.auth-token}") String authToken,
            @Value("${twilio.webhook.validate-signature:true}") boolean validateSignature) {
        this.agent = agent;
        this.rateLimiter = rateLimiter;
        this.twilioValidator = new RequestValidator(authToken);
        this.validateSignature = validateSignature;
    }

    /**
     * Twilio calls this endpoint when a customer sends a WhatsApp message.
     *
     * Twilio POST params include:
     *   - From      → customer's WhatsApp number e.g. "whatsapp:+254712345678"
     *   - To        → our Twilio number e.g. "whatsapp:+14155238886"
     *   - Body      → the message text
     *   - NumMedia  → number of media attachments (images etc.)
     *   - MessageSid → unique ID for this specific message (used for dedup)
     */
    @PostMapping(
            value = "/whatsapp",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
            produces = MediaType.APPLICATION_XML_VALUE
    )
    public ResponseEntity<String> handleInboundMessage(
            @RequestParam String From,
            @RequestParam String Body,
            @RequestParam(defaultValue = "0") String NumMedia,
            @RequestParam(required = false) String MediaContentType0,
            @RequestParam(required = false) String MessageSid,
            HttpServletRequest request,
            @RequestHeader(value = "X-Twilio-Signature", required = false) String twilioSignature,
            @RequestParam MultiValueMap<String, String> allParams
    ) {
        log.info("Inbound WhatsApp | From: {} | MessageSid: {} | Body: {}", From, MessageSid, Body);

        // ── 1. Validate the request is genuinely from Twilio ─────────────────
        if (validateSignature && !isValidTwilioRequest(request, twilioSignature, allParams)) {
            log.warn("Invalid Twilio signature from {}", request.getRemoteAddr());
            return ResponseEntity.status(403).body(twiml("Unauthorized"));
        }

        // ── 2. Duplicate-message check ────────────────────────────────────────
        //    If Twilio is retrying a message we already handled, don't process
        //    it again — just acknowledge with an empty TwiML response.
        if (MessageSid != null && isDuplicateMessage(MessageSid)) {
            log.info("Duplicate MessageSid {} from {} — skipping reprocessing", MessageSid, From);
            return ResponseEntity.ok(twiml("")); // empty reply, Twilio already delivered the real one
        }

        // ── 3. Rate-limit check, per phone number ─────────────────────────────
        if (!rateLimiter.tryAcquire(From)) {
            log.warn("Rate limit exceeded for {}", From);
            return ResponseEntity.ok(twiml(
                    "You're sending messages a bit fast! Please wait a moment and try again."));
        }

        // ── 4. Use the customer's WhatsApp number as the session ID ──────────
        //    This means the AI remembers the full conversation history
        //    for each unique customer, even across multiple messages.
        String sessionId = From; // e.g. "whatsapp:+254712345678"

        // ── 5. Handle media (images, documents) gracefully ───────────────────
        String messageText = Body;
        int numMedia = parseNumMediaSafely(NumMedia);
        if (numMedia > 0) {
            messageText = Body.isBlank()
                    ? "[Customer sent an image/file — please describe what you need in text]"
                    : Body + " [Customer also sent an attachment]";
        }

        // ── 6. Get AI response ────────────────────────────────────────────────
        String reply;
        try {
            reply = agent.chat(sessionId, messageText);
        } catch (Exception e) {
            log.error("Agent error for session {}: {}", sessionId, e.getMessage(), e);
            reply = "Sorry, I ran into a problem. Please try again or call us on 0141355101.";
        }

        // ── 7. Return TwiML response — Twilio sends this to the customer ──────
        log.info("Replying to {} | Reply: {}", From, reply);
        return ResponseEntity.ok(twiml(reply));
    }

    /**
     * Health check endpoint — Twilio sometimes pings this to verify the webhook URL.
     */
    @GetMapping("/whatsapp")
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("Urban Link KE WhatsApp Webhook is running \u2705");
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Safely parses NumMedia. Previously this was:
     *     Integer.parseInt(NumMedia)
     * with NO error handling — unlike every other piece of input in this
     * file. If Twilio ever sent something unexpected here, this would throw
     * an UNCAUGHT NumberFormatException, bypassing even our own try/catch
     * around agent.chat(...), and surface as a raw, ungraceful 500 error.
     * Now it fails safe: defaults to 0 (treat as "no media") and logs a warning.
     */
    private int parseNumMediaSafely(String numMedia) {
        try {
            return Integer.parseInt(numMedia);
        } catch (NumberFormatException e) {
            log.warn("Unexpected NumMedia value '{}', defaulting to 0", numMedia);
            return 0;
        }
    }

    /**
     * Returns true if we've already processed this MessageSid recently.
     * Also opportunistically cleans up old entries so this map doesn't grow
     * forever.
     */
    private boolean isDuplicateMessage(String messageSid) {
        long now = System.currentTimeMillis();

        // Clean up old entries occasionally (simple, not perfectly efficient,
        // but this map stays small given the short window and real traffic).
        recentlySeenMessageSids.entrySet().removeIf(
                entry -> now - entry.getValue() > DEDUPLICATION_WINDOW_MS);

        Long previouslySeenAt = recentlySeenMessageSids.putIfAbsent(messageSid, now);
        return previouslySeenAt != null;
    }

    /**
     * Builds a TwiML MessagingResponse — this is what Twilio reads to reply
     * to the customer on WhatsApp.
     *
     * Format:
     * <?xml version="1.0" encoding="UTF-8"?>
     * <Response>
     *     <Message>Your reply here</Message>
     * </Response>
     */
    private String twiml(String message) {
        // Escape XML special characters to prevent malformed TwiML
        String safeMessage = message
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");

        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <Response>
                    <Message>%s</Message>
                </Response>
                """.formatted(safeMessage);
    }

    /**
     * Validates that the incoming request is genuinely from Twilio
     * using their HMAC-SHA1 signature. This prevents anyone else
     * from posting fake messages to your webhook.
     *
     * See: https://www.twilio.com/docs/usage/security
     */
    private boolean isValidTwilioRequest(
            HttpServletRequest request,
            String twilioSignature,
            MultiValueMap<String, String> params) {

        if (twilioSignature == null || twilioSignature.isBlank()) {
            log.warn("Missing X-Twilio-Signature header");
            return false;
        }

        // Reconstruct the full URL Twilio called
        String url = request.getRequestURL().toString();

        // Flatten MultiValueMap to Map<String, String> for Twilio validator
        Map<String, String> flatParams = new HashMap<>();
        params.forEach((key, values) -> {
            if (!values.isEmpty()) flatParams.put(key, values.get(0));
        });

        try {
            return twilioValidator.validate(url, flatParams, twilioSignature);
        } catch (Exception e) {
            log.error("Twilio signature validation error: {}", e.getMessage());
            return false;
        }
    }
}