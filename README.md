# Book My Show (BMS) — Enhanced

A production-ready Spring Boot ticket booking system with Redis caching, Kafka notifications, Razorpay payments, and rate limiting.

---

## What's New

| Feature | Details |
|---|---|
| **Redis Cache** | Movies, theaters, shows cached with configurable TTLs. Bucket4j rate limiting backed by Redis. |
| **Rate Limiting** | 10 booking requests/min per IP. 100 general API requests/min per IP. Returns HTTP 429 with JSON error. |
| **Kafka** | 4 topics: `booking-confirmed`, `booking-cancelled`, `payment-success`, `payment-failed` |
| **Razorpay Payment** | Full 3-step flow: create order → verify signature → confirm booking |
| **Email Notifications** | HTML emails on booking confirmed, cancelled, payment success/failure via async Kafka consumer |

---

## Architecture

```
Client
  │
  ├── POST /api/payments/create-order   → Lock seats → Razorpay order → Store in Redis (10min TTL)
  │
  ├── [User pays on Razorpay checkout]
  │
  ├── POST /api/payments/verify         → Verify HMAC signature → Confirm booking in DB → Kafka event
  │                                                                                           │
  │                                                                                    Kafka Consumer
  │                                                                                           │
  │                                                                                    Email Service (Async)
  │                                                                                           │
  └── POST /api/payments/failure        → Release locked seats → Kafka event → Failure email
```

---

## Quick Start

### 1. Start infrastructure
```bash
docker-compose up -d
```
This starts MySQL, Redis, Kafka, Zookeeper, and Kafka UI (http://localhost:8090).

### 2. Configure environment
```bash
cp .env.example .env
# Edit .env with your credentials
```

### 3. Run the application
```bash
./mvnw spring-boot:run
```

Or with environment variables:
```bash
MAIL_USERNAME=you@gmail.com \
MAIL_PASSWORD=your-app-password \
RAZORPAY_KEY_ID=rzp_test_xxx \
RAZORPAY_KEY_SECRET=your_secret \
./mvnw spring-boot:run
```

---

## Payment API

### Step 1 — Create Razorpay Order
```http
POST /api/payments/create-order
Authorization: Bearer <token>
Content-Type: application/json

{
  "userId": 1,
  "showId": 1,
  "seatIds": [1, 2],
  "paymentMethod": "UPI"
}
```
**Response:**
```json
{
  "razorpayOrderId": "order_xxx",
  "pendingBookingId": "uuid",
  "amount": 500.0,
  "currency": "INR",
  "keyId": "rzp_test_xxx",
  "status": "created"
}
```

### Step 2 — Open Razorpay Checkout on frontend
```javascript
const options = {
  key: response.keyId,
  amount: response.amount * 100,
  currency: response.currency,
  order_id: response.razorpayOrderId,
  handler: function(paymentResponse) {
    // Call /api/payments/verify
    fetch('/api/payments/verify', {
      method: 'POST',
      headers: { 'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        razorpayOrderId: paymentResponse.razorpay_order_id,
        razorpayPaymentId: paymentResponse.razorpay_payment_id,
        razorpaySignature: paymentResponse.razorpay_signature,
        pendingBookingId: response.pendingBookingId
      })
    });
  }
};
new Razorpay(options).open();
```

### Step 3 — Verify Payment
```http
POST /api/payments/verify
Authorization: Bearer <token>
Content-Type: application/json

{
  "razorpayOrderId": "order_xxx",
  "razorpayPaymentId": "pay_xxx",
  "razorpaySignature": "computed_hmac",
  "pendingBookingId": "uuid"
}
```

### Payment Failure
```http
POST /api/payments/failure
Authorization: Bearer <token>

{
  "pendingBookingId": "uuid",
  "razorpayOrderId": "order_xxx",
  "reason": "Card declined"
}
```

---

## Kafka Topics

| Topic | Published when | Email triggered |
|---|---|---|
| `booking-confirmed` | Booking confirmed (both Razorpay and simulation path) | ✅ Booking confirmation |
| `booking-cancelled` | Booking cancelled | ✅ Cancellation + refund notice |
| `payment-success` | Razorpay payment verified | ✅ Payment receipt |
| `payment-failed` | Razorpay payment failed | ✅ Failure + retry prompt |

View topics and messages at **http://localhost:8090** (Kafka UI).

---

## Redis Cache

| Cache Name | Key Pattern | TTL |
|---|---|---|
| `movies` | `movies::all`, `movies::1`, `movies::lang_Hindi` | 1 hour |
| `theaters` | `theaters::all` | 2 hours |
| `shows` | `shows::1` | 30 minutes |
| Rate limiting | `booking:<ip>`, `api:<ip>` | Rolling window |

---

## Gmail App Password Setup

1. Go to **Google Account → Security**
2. Enable **2-Step Verification**
3. Go to **App Passwords** (search for it)
4. Select **Mail** and **Windows Computer**
5. Copy the 16-character password → use as `MAIL_PASSWORD`

---

## Razorpay Test Credentials

Use test cards from https://razorpay.com/docs/payments/payments/test-card-upi-details/

Test card: `4111 1111 1111 1111` | Expiry: any future | CVV: any 3 digits
