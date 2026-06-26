package com.urbanlink.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    /**
     * Expose a ChatClient.Builder bean so Spring AI auto-configures it
     * with the OpenAI model from application.yml, and our Agent can inject it.
     */
    @Bean
    public ChatClient.Builder chatClientBuilder(
            org.springframework.ai.chat.model.ChatModel chatModel) {
        return ChatClient.builder(chatModel);
    }
}
