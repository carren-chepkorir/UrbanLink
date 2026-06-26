# 🛵 Urban Link KE — AI Order Automation System

> Spring AI-powered conversational order assistant for Urban Link KE delivery services.

---

## 📐 Architecture

```
Customer (Browser/WhatsApp)
    │
    ▼
ChatController  (/api/chat/*)
    │
    ▼
UrbanLinkAgent  (Spring AI ChatClient + System Prompt)
    │
    ├── Tool: getPriceEstimate()       → Returns KES pricing
    ├── Tool: saveConfirmedOrder()     → Saves to DB + notifies agent
    └── Tool: getOrdersForSession()    → Checks existing orders
              │
              ▼
         OrderService
              │
              ├── OrderRepository (JPA → PostgreSQL / H2)
              └── WhatsAppService (Twilio API → Agent's WhatsApp)
```

---

## 🚀 Quick Start

### 1. Prerequisites
- Java 21+
- Maven 3.9+
- OpenAI API key
- Twilio account with WhatsApp sandbox enabled

### 2. Clone & Configure

```bash
git clone <repo>
cd urbanlink-ai

cp .env.example .env
# Edit .env with your real keys
export $(cat .env | xargs)
```

### 3. Run (H2 in-memory DB — zero config)

```bash
./mvnw spring-boot:run
```

Open: http://localhost:8080

---

## 🔑 Environment Variables

| Variable | Description | Required |
|---|---|---|
| `OPENAI_API_KEY` | Your OpenAI API key | ✅ |
| `TWILIO_ACCOUNT_SID` | Twilio Account SID | ✅ |
| `TWILIO_AUTH_TOKEN` | Twilio Auth Token | ✅ |
| `TWILIO_WHATSAPP_FROM` | Twilio WhatsApp sender number | ✅ |
| `AGENT_WHATSAPP_NUMBER` | Urban Link agent's WhatsApp | ✅ |
| `DB_URL` | JDBC URL (default: H2 in-memory) | ❌ |
| `DB_USERNAME` | DB username | ❌ |
| `DB_PASSWORD` | DB password | ❌ |

---

## 📡 API Endpoints

### Chat

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/chat/start` | Start a new session, get greeting |
| `POST` | `/api/chat/message` | Send a message, get AI reply |

**Request body for `/api/chat/message`:**
```json
{
  "sessionId": "abc-123",
  "message": "I need to send a package to Kilimani"
}
```

**Response:**
```json
{
  "sessionId": "abc-123",
  "reply": "No worries! I can help with that. Is the package currently in the CBD area?"
}
```

### Orders (Agent Dashboard)

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/orders/pending` | List all pending orders |
| `GET` | `/api/orders/{id}` | Get a specific order |
| `PATCH` | `/api/orders/{id}/status?status=IN_PROGRESS` | Update order status |

---

## 💬 Sample Conversation Flow

```
Customer: Hi
Agent:    Hello! Welcome to Urban Link KE 🛵 How can I help you today?

Customer: I want to buy something from Carrefour Westlands
Agent:    Happy to help! That sounds like Personal Shopping. 
          What item do you need, and where should we deliver it?

Customer: A can of paint, deliver to my house in South B
Agent:    Got it! For personal shopping, the price ranges from KES 500–2,000
          depending on time and complexity. Could I get:
          1. Your full name?
          2. Your phone number?

Customer: Jane Wanjiku, 0712345678
Agent:    Perfect Jane! Let me confirm your order:
          📦 Service: Personal Shopping
          🛍 Item: Can of paint
          📍 From: Carrefour Westlands → South B
          💰 Estimated: KES 500–800
          
          Shall I go ahead and confirm? (Yes/No)

Customer: Yes
Agent:    ✅ Order #42 confirmed! Our agent will contact you shortly on 0712345678.
```

---

## 📦 Service Types & Pricing

| Service | Code | Price |
|---|---|---|
| Single Purchase in CBD | `SINGLE_PURCHASE_CBD` | KES 250 |
| Delivery in CBD | `DELIVERY_IN_CBD` | KES 150 |
| Personal Shopping | `PERSONAL_SHOPPING` | KES 500–2,000 |
| Delivery Outside CBD | `DELIVERY_OUTSIDE_CBD` | KES 350–1,000 |
| Consolidating Items | `CONSOLIDATION` | KES 250 |

---

## 🔧 Twilio WhatsApp Setup

1. Sign up at https://www.twilio.com
2. Go to **Messaging → Try it out → Send a WhatsApp message**
3. Join the sandbox by sending `join <sandbox-word>` to the Twilio number
4. Set `TWILIO_WHATSAPP_FROM=+14155238886` (sandbox) or your approved number
5. The agent's number (`0141355101`) must also join the sandbox during development

For production: Apply for a **WhatsApp Business** number through Twilio.

---

## 🗄️ Production Deployment

Switch from H2 to PostgreSQL:

```yaml
# application-prod.yml
spring:
  datasource:
    url: jdbc:postgresql://your-db-host:5432/urbanlink
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
    driver-class-name: org.postgresql.Driver
```

Run with prod profile:
```bash
java -jar urbanlink-ai.jar --spring.profiles.active=prod
```

---

## 🧪 Running Tests

```bash
./mvnw test -DOPENAI_API_KEY=your-key
```

---

## 📁 Project Structure

```
src/main/java/com/urbanlink/
├── UrbanLinkApplication.java      # Entry point
├── agent/
│   └── UrbanLinkAgent.java        # Spring AI ChatClient + system prompt
├── config/
│   ├── AiConfig.java              # ChatClient.Builder bean
│   └── GlobalExceptionHandler.java
├── controller/
│   ├── ChatController.java        # /api/chat/* endpoints
│   └── OrderController.java       # /api/orders/* endpoints
├── model/
│   ├── Order.java                 # JPA order entity
│   └── ChatMessage.java           # Chat history entity
├── repository/
│   ├── OrderRepository.java
│   └── ChatMessageRepository.java
├── service/
│   ├── OrderService.java          # Business logic
│   └── WhatsAppService.java       # Twilio integration
└── tools/
    └── OrderTools.java            # Spring AI @Tool methods

src/main/resources/
├── application.yml
└── static/index.html              # Chat UI
```
