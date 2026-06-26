package com.urbanlink.service;

import com.twilio.Twilio;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import com.urbanlink.model.Order;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class WhatsAppService {

    @Value("${twilio.account-sid}")
    private String accountSid;

    @Value("${twilio.auth-token}")
    private String authToken;

    @Value("${twilio.whatsapp.from}")
    private String fromNumber;

    @Value("${twilio.whatsapp.to}")
    private String agentNumber;

    @PostConstruct
    public void init() {
        Twilio.init(accountSid, authToken);
        log.info("Twilio WhatsApp service initialized. Agent number: {}", agentNumber);
    }

    /**
     * Sends a new order notification to the Urban Link agent via WhatsApp.
     */
    public void notifyAgentNewOrder(Order order) {
        String messageBody = buildNewOrderMessage(order);
        sendWhatsApp(agentNumber, messageBody);
        log.info("New order notification sent for Order #{}", order.getId());
    }

    /**
     * Sends an order confirmation to the customer.
     */
    public void notifyCustomerConfirmation(Order order) {
        if (order.getPhoneNumber() == null || order.getPhoneNumber().isBlank()) {
            log.warn("No phone number for customer on Order #{}", order.getId());
            return;
        }

        // Format Kenyan number with country code
        String customerWhatsApp = formatKenyanNumber(order.getPhoneNumber());
        String messageBody = buildCustomerConfirmationMessage(order);
        sendWhatsApp(customerWhatsApp, messageBody);
        log.info("Customer confirmation sent for Order #{}", order.getId());
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private void sendWhatsApp(String toNumber, String body) {
        try {
            Message message = Message.creator(
                    new PhoneNumber("whatsapp:" + toNumber),
                    new PhoneNumber("whatsapp:" + fromNumber),
                    body
            ).create();

            log.debug("WhatsApp message sent. SID: {}", message.getSid());
        } catch (Exception e) {
            log.error("Failed to send WhatsApp message to {}: {}", toNumber, e.getMessage());
        }
    }

    private String buildNewOrderMessage(Order order) {
        return String.format("""
                🛵 *NEW URBAN LINK ORDER #%d*
                ─────────────────────────
                👤 *Customer:* %s
                📞 *Phone:* %s
                📦 *Service:* %s
                🛍 *Item:* %s
                📍 *Pickup:* %s
                🏠 *Delivery:* %s
                💰 *Quoted Price:* KES %d
                ─────────────────────────
                Reply to confirm or call the customer.
                """,
                order.getId(),
                order.getCustomerName(),
                order.getPhoneNumber(),
                formatServiceType(order.getServiceType()),
                order.getItemDescription(),
                order.getPickupLocation(),
                order.getDeliveryLocation(),
                order.getQuotedPriceKes()
        );
    }

    private String buildCustomerConfirmationMessage(Order order) {
        return String.format("""
                ✅ *Urban Link KE - Order Confirmed!*
                ─────────────────────────
                Hi %s! Your order #%d has been received.
                
                📦 *Service:* %s
                🛍 *Item:* %s
                💰 *Price:* KES %d
                
                Our agent will contact you shortly.
                📞 Questions? Call: 0141355101
                
                _We Link. We Deliver._ 🚀
                """,
                order.getCustomerName(),
                order.getId(),
                formatServiceType(order.getServiceType()),
                order.getItemDescription(),
                order.getQuotedPriceKes()
        );
    }

    private String formatServiceType(Order.ServiceType type) {
        return switch (type) {
            case SINGLE_PURCHASE_CBD   -> "Single Purchase in CBD";
            case DELIVERY_IN_CBD       -> "Delivery in CBD";
            case PERSONAL_SHOPPING     -> "Personal Shopping";
            case DELIVERY_OUTSIDE_CBD  -> "Delivery Outside CBD";
            case CONSOLIDATION         -> "Consolidating Items";
        };
    }

    private String formatKenyanNumber(String phone) {
        // Normalize: 07xx -> +2547xx
        String cleaned = phone.replaceAll("[^0-9]", "");
        if (cleaned.startsWith("0") && cleaned.length() == 10) {
            return "+254" + cleaned.substring(1);
        }
        if (cleaned.startsWith("254")) {
            return "+" + cleaned;
        }
        return "+" + cleaned;
    }
}
