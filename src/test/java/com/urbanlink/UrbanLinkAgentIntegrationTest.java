package com.urbanlink;

import com.urbanlink.agent.UrbanLinkAgent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class UrbanLinkAgentIntegrationTest {

    @Autowired
    private UrbanLinkAgent agent;

    @Test
    void shouldRespondToGreeting() {
        String sessionId = UUID.randomUUID().toString();
        String response = agent.chat(sessionId, "Hello");
        assertThat(response).isNotBlank();
        System.out.println("Agent greeting: " + response);
    }

    @Test
    void shouldIdentifyDeliveryRequest() {
        String sessionId = UUID.randomUUID().toString();
        String response = agent.chat(sessionId,
                "I need someone to pick up a package from Westlands and deliver it to Kilimani");
        assertThat(response).isNotBlank();
        System.out.println("Agent response: " + response);
    }
}
