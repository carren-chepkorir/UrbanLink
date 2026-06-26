package com.urbanlink.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simple per-phone-number rate limiter.
 *
 * WHY THIS FILE EXISTS:
 * Every single WhatsApp message that reaches your webhook triggers a REAL,
 * BILLED call to your LLM provider (and now, also a database write/read for
 * chat memory). Nothing was stopping one customer — or a malicious actor who
 * discovers your webhook URL and somehow gets past Twilio's signature check,
 * or simply a buggy client retrying rapidly — from sending hundreds of
 * messages a minute and running up a real bill with no limit.
 *
 * This class tracks how many messages each phone number has sent in the
 * current 60-second window, and rejects anything over the configured limit
 * BEFORE it reaches UrbanLinkAgent (i.e., before it costs you any LLM tokens).
 *
 * NOTE ON SCALE: this implementation stores counts in a plain in-memory Map.
 * That's perfectly fine for a single server instance. If you ever run
 * multiple instances behind a load balancer, this would need to move to
 * a shared store (e.g. Redis) so all instances share the same counts —
 * flagging that now so it's not a surprise later.
 */
@Component
public class WhatsAppRateLimiter {

    private final int maxMessagesPerMinute;

    // One counter bucket per phone number, e.g. "whatsapp:+254712345678" -> Bucket
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public WhatsAppRateLimiter(
            @Value("${urbanlink.rate-limit.max-messages-per-minute:10}") int maxMessagesPerMinute) {
        this.maxMessagesPerMinute = maxMessagesPerMinute;
    }

    /**
     * @return true if this phone number is allowed to send another message
     *         right now; false if they've exceeded the limit for this window.
     */
    public boolean tryAcquire(String phoneNumber) {
        Bucket bucket = buckets.computeIfAbsent(phoneNumber, k -> new Bucket());
        return bucket.tryConsume(maxMessagesPerMinute);
    }

    /**
     * One sliding 60-second counting window per phone number.
     */
    private static class Bucket {
        private final AtomicInteger count = new AtomicInteger(0);
        private volatile Instant windowStart = Instant.now();

        synchronized boolean tryConsume(int max) {
            Instant now = Instant.now();
            // If more than 60 seconds have passed since the window started,
            // reset the counter — a brand new window begins.
            if (now.isAfter(windowStart.plusSeconds(60))) {
                windowStart = now;
                count.set(0);
            }
            return count.incrementAndGet() <= max;
        }
    }
}