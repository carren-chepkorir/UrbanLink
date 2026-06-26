package com.urbanlink;

import com.urbanlink.agent.UrbanLinkAgent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WhatsAppWebhookControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UrbanLinkAgent agent;

    @Test
    void shouldReturnTwimlResponse() throws Exception {
        when(agent.chat(anyString(), anyString()))
                .thenReturn("Hello! Welcome to Urban Link KE. How can I help you?");

        mockMvc.perform(post("/webhook/whatsapp")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("From", "whatsapp:+254712345678")
                        .param("To", "whatsapp:+14155238886")
                        .param("Body", "Hi I need a delivery")
                        .param("NumMedia", "0"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_XML))
                .andExpect(xpath("/Response/Message").string(
                        "Hello! Welcome to Urban Link KE. How can I help you?"));
    }

    @Test
    void shouldUseFromNumberAsSessionId() throws Exception {
        String customerNumber = "whatsapp:+254712345678";

        when(agent.chat(customerNumber, "I need help"))
                .thenReturn("Sure! What do you need?");

        mockMvc.perform(post("/webhook/whatsapp")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("From", customerNumber)
                        .param("To", "whatsapp:+14155238886")
                        .param("Body", "I need help")
                        .param("NumMedia", "0"))
                .andExpect(status().isOk())
                .andExpect(xpath("/Response/Message").string("Sure! What do you need?"));
    }

    @Test
    void shouldHandleMediaMessage() throws Exception {
        when(agent.chat(anyString(), anyString())).thenReturn("Got it!");

        mockMvc.perform(post("/webhook/whatsapp")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("From", "whatsapp:+254712345678")
                        .param("To", "whatsapp:+14155238886")
                        .param("Body", "")
                        .param("NumMedia", "1")
                        .param("MediaContentType0", "image/jpeg"))
                .andExpect(status().isOk());
    }
}
