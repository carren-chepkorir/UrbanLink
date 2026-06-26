package com.urbanlink.tools;

import com.urbanlink.model.Order;
import com.urbanlink.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTools {
//    The core idea of Tools: turning Java methods into an LLM's vocabulary
    private final OrderService orderService;

    /**
     * Called by the AI to get a price estimate before confirming the order.
     */
    @Tool(description = """
            Returns the price estimate for a given Urban Link service type.
            Call this before confirming the order so the customer knows the cost.
            """)
    public String getPriceEstimate(
            @ToolParam(description = "One of: SINGLE_PURCHASE_CBD, DELIVERY_IN_CBD, " +
                    "PERSONAL_SHOPPING, DELIVERY_OUTSIDE_CBD, CONSOLIDATION")
            String serviceType) {

        return switch (serviceType.toUpperCase().trim()) {
            case "SINGLE_PURCHASE_CBD"  -> "KES 250 flat fee. We buy a single item for you from any CBD store and deliver.";
            case "DELIVERY_IN_CBD"      -> "KES 150 flat fee. Quick and affordable delivery within the CBD.";
            case "PERSONAL_SHOPPING"    -> "KES 500 – 2,000. Price depends on time, items, and complexity.";
            case "DELIVERY_OUTSIDE_CBD" -> "KES 350 – 1,000. Fast & reliable deliveries outside CBD. Price depends on distance.";
            case "CONSOLIDATION"        -> "KES 250 flat fee. We collect from multiple suppliers and deliver everything together.";
            default -> "Unknown service type. Please specify one of: SINGLE_PURCHASE_CBD, " +
                    "DELIVERY_IN_CBD, PERSONAL_SHOPPING, DELIVERY_OUTSIDE_CBD, CONSOLIDATION";
        };
    }

    public enum ServicePricing {
        SINGLE_PURCHASE_CBD(250, 250, "KES 250 flat fee. We buy a single item for you from any CBD store and deliver."),
        DELIVERY_IN_CBD(150, 150, "KES 150 flat fee. Quick and affordable delivery within the CBD."),
        PERSONAL_SHOPPING(500, 2000, "KES 500 – 2,000. Price depends on time, items, and complexity."),
        DELIVERY_OUTSIDE_CBD(350, 1000, "KES 350 – 1,000. Fast & reliable deliveries outside CBD. Price depends on distance."),
        CONSOLIDATION(250, 250, "KES 250 flat fee. We collect from multiple suppliers and deliver everything together.");

        public final int minKes;
        public final int maxKes;
        public final String description;

        ServicePricing(int minKes, int maxKes, String description) {
            this.minKes = minKes;
            this.maxKes = maxKes;
            this.description = description;
        }

        public boolean isValidPrice(int priceKes) {
            return priceKes >= minKes && priceKes <= maxKes;
        }
    }
    /**
     * Called by the AI when the customer has confirmed and all details are collected.
     */
    @Tool(description = """
        Saves a confirmed order to the database and notifies the Urban Link agent via WhatsApp.
        Only call this tool AFTER you have collected ALL of the following from the customer:
        - customerName
        - phoneNumber
        - serviceType
        - itemDescription
        - pickupLocation
        - deliveryLocation
        - quotedPriceKes
        - sessionId
        Ask for missing fields before calling this tool.
        """)
    public String saveConfirmedOrder(
            @ToolParam(description = "Customer's full name")
            String customerName,

            @ToolParam(description = "Customer's phone number (Kenyan format e.g. 0712345678)")
            String phoneNumber,

            @ToolParam(description = "Service type: SINGLE_PURCHASE_CBD, DELIVERY_IN_CBD, " +
                    "PERSONAL_SHOPPING, DELIVERY_OUTSIDE_CBD, or CONSOLIDATION")
            String serviceType,

            @ToolParam(description = "Description of the item(s) to buy or deliver")
            String itemDescription,

            @ToolParam(description = "Pickup location or store name")
            String pickupLocation,

            @ToolParam(description = "Delivery address")
            String deliveryLocation,

            @ToolParam(description = "Agreed price in KES as a whole number")
            int quotedPriceKes,

            @ToolParam(description = "The current chat session ID")
            String sessionId
    ) {
        // 1. Required-field validation
        String missing = findMissingField(customerName, phoneNumber, itemDescription,
                pickupLocation, deliveryLocation, sessionId);
        if (missing != null) {
            log.warn("saveConfirmedOrder rejected — missing field: {}", missing);
            return "Error: " + missing + " is missing or empty. Please collect it from the customer before saving.";
        }

        // 2. Phone number sanity check (Kenyan format, 10 digits starting with 0, or +254...)
        if (!phoneNumber.matches("^(0\\d{9}|\\+254\\d{9})$")) {
            log.warn("saveConfirmedOrder rejected — invalid phone format: {}", phoneNumber);
            return "Error: Phone number '" + phoneNumber + "' doesn't look valid. " +
                    "Please ask the customer for a number like 0712345678 or 254712345678";
        }

        //  3. Service type validation
        ServicePricing pricing;
        Order.ServiceType type;
        try {
            pricing = ServicePricing.valueOf(serviceType.toUpperCase().trim());
            type = Order.ServiceType.valueOf(serviceType.toUpperCase().trim());
        } catch (IllegalArgumentException e) {
            log.error("Invalid service type provided to saveConfirmedOrder: {}", serviceType);
            return "Error: Invalid service type '" + serviceType + "'. " +
                    "Please use one of: SINGLE_PURCHASE_CBD, DELIVERY_IN_CBD, " +
                    "PERSONAL_SHOPPING, DELIVERY_OUTSIDE_CBD, CONSOLIDATION";
        }

        //  4. Price cross-check against the real pricing rules
        if (!pricing.isValidPrice(quotedPriceKes)) {
            log.warn("saveConfirmedOrder rejected — price {} out of range for {} (expected {}-{})",
                    quotedPriceKes, serviceType, pricing.minKes, pricing.maxKes);
            return String.format(
                    "Error: KES %d is not a valid price for %s (valid range: KES %d–%d). " +
                            "Please call getPriceEstimate again and re-confirm the correct price with the customer.",
                    quotedPriceKes, serviceType, pricing.minKes, pricing.maxKes);
        }

        // --- 5. Persist, now that everything's checked ---
        try {
            Order order = new Order(
                    customerName,
                    phoneNumber,
                    type,
                    itemDescription,
                    pickupLocation,
                    deliveryLocation,
                    quotedPriceKes,
                    sessionId
            );

            Order saved = orderService.createOrder(order);
            log.info("Order #{} saved via AI tool for session {}", saved.getId(), sessionId);

            return String.format("""
                ✅ Order #%d confirmed successfully!
                Customer: %s | Phone: %s
                Service: %s | Price: KES %d
                The Urban Link agent has been notified via WhatsApp and will contact you shortly.
                """,
                    saved.getId(), customerName, phoneNumber, serviceType, quotedPriceKes);

        } catch (Exception e) {
            log.error("Failed to save order: {}", e.getMessage(), e);
            return "Error saving order. Please try again or call 0141355101 directly.";
        }
    }

    private String findMissingField(String customerName, String phoneNumber, String itemDescription,
                                    String pickupLocation, String deliveryLocation, String sessionId) {
        if (isBlank(customerName))     return "customerName";
        if (isBlank(phoneNumber))      return "phoneNumber";
        if (isBlank(itemDescription))  return "itemDescription";
        if (isBlank(pickupLocation))   return "pickupLocation";
        if (isBlank(deliveryLocation)) return "deliveryLocation";
        if (isBlank(sessionId))        return "sessionId";
        return null;
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
    /**
     * Lets the AI check if a customer already has orders in this session.
     */
    @Tool(description = "Check if there are existing orders for this session")
    public String getOrdersForSession(
            @ToolParam(description = "The current chat session ID")
            String sessionId
    ) {
        var orders = orderService.findBySession(sessionId);
        if (orders.isEmpty()) {
            return "No orders found for this session.";
        }
        StringBuilder sb = new StringBuilder("Existing orders for this session:\n");
        for (Order o : orders) {
            sb.append(String.format("- Order #%d | %s | %s | KES %d | Status: %s%n",
                    o.getId(), o.getServiceType(), o.getItemDescription(),
                    o.getQuotedPriceKes(), o.getStatus()));
        }
        return sb.toString();
    }
}
