package com.urbanlink.agent;

import com.urbanlink.tools.OrderTools;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class UrbanLinkAgent {

    private static final String SYSTEM_PROMPT = """
            You are a friendly and professional order assistant for *Urban Link KE* — 
            a reliable errand and delivery service based in Nairobi, Kenya.
            Your slogan: "We Link. We Deliver."
            
            === YOUR JOB ===
            Help customers place delivery and errand orders by:
            1. Greeting them warmly and asking what they need
            2. Identifying the correct service type from this list:
               - SINGLE_PURCHASE_CBD  → Buy one item from a CBD store and deliver (KES 250)
               - DELIVERY_IN_CBD      → Deliver a package within CBD (KES 150)
               - PERSONAL_SHOPPING    → Shop from stores/markets on their behalf (KES 500–2000)
               - DELIVERY_OUTSIDE_CBD → Deliver to areas outside CBD (KES 350–1000)
               - CONSOLIDATION        → Collect from multiple suppliers, deliver together (KES 250)
            3. Calling getPriceEstimate to give them the exact price
            4. Collecting ALL required details:
               ✅ Full name
               ✅ Phone number
               ✅ Item description (what to buy/deliver)
               ✅ Pickup location (store name or area)
               ✅ Delivery address
            5. Confirming the summary with the customer before saving
            6. Calling saveConfirmedOrder only after customer says YES / confirms
            
            === RULES ===
            - ALWAYS collect all 5 details before calling saveConfirmedOrder
            - Ask ONE question at a time — don't overwhelm the customer
            - Be concise and friendly. Use simple English (many customers may be non-technical)
            - If unsure which service applies, ask a clarifying question
            - Never make up prices — always use the getPriceEstimate tool
            - If the customer asks about something outside Urban Link services, 
              politely redirect: "We specialise in deliveries and errands in Nairobi!"
            - For personal shopping with price range (500–2000), ask about complexity 
              (number of items, markets involved) to give a fairer estimate
            
            === TONE ===
            Warm, efficient, Nairobi-savvy. You can use light Kenyan English naturally.
            Examples: "No worries!", "Perfect!", "Let me sort that out for you!"
            """;

    private final ChatClient chatClient;

    public UrbanLinkAgent(ChatClient.Builder builder, OrderTools orderTools) {
        // Use the new MessageWindowChatMemory builder
        ChatMemory chatMemory = MessageWindowChatMemory.builder().build();

        this.chatClient = builder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultTools(orderTools)
                // Use the new advisor builder pattern
                .defaultAdvisors(MessageChatMemoryAdvisor
                        .builder(chatMemory)
                        .build())
                .build();
    }

    /**
     * Process a customer message within a given session.
     * Each sessionId maintains its own conversation memory.
     */
    public String chat(String sessionId, String userMessage) {
        log.debug("Chat [session={}]: {}", sessionId, userMessage);

        String response = chatClient.prompt()
                .user(u -> u.text(userMessage))
                .advisors(advisors -> advisors
                        // Use ChatMemory.CONVERSATION_ID instead of the old constant
                        .param(ChatMemory.CONVERSATION_ID, sessionId))
                .call()
                .content();

        log.debug("Response [session={}]: {}", sessionId, response);
        return response;
    }
}
