package com.cfs.bms.payment;

import com.cfs.bms.dto.*;
import com.cfs.bms.event.BookingEvent;
import com.cfs.bms.event.PaymentEvent;
import com.cfs.bms.exception.ResourceNotFoundException;
import com.cfs.bms.exception.SeatUnavailableException;
import com.cfs.bms.kafka.BookingEventProducer;
import com.cfs.bms.model.*;
import com.cfs.bms.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import jakarta.transaction.Transactional;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Full Razorpay payment flow:
 *  1. createOrder()         → locks seats, creates Razorpay order, stores pending booking in Redis
 *  2. verifyPayment()       → HMAC-SHA256 signature check, confirms booking in DB, publishes Kafka events
 *  3. handlePaymentFailure() → releases locked seats, publishes payment-failed event
 */
@Service
public class RazorpayPaymentService {

    private static final Logger log = LoggerFactory.getLogger(RazorpayPaymentService.class);
    private static final String PENDING_BOOKING_PREFIX = "pending_booking:";

    private final RazorpayClient razorpayClient;
    private final RedisTemplate<String, Object> redisTemplate;
    private final BookingEventProducer eventProducer;
    private final CacheManager cacheManager;

    // FIX: ObjectMapper is injected so we can safely convert the raw Redis value
    // back to PendingBookingData (Redis returns a LinkedHashMap, not the class directly)
    private final ObjectMapper objectMapper;

    private final UserRepository userRepository;
    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;
    private final BookingRepository bookingRepository;

    @Value("${razorpay.key.id}")
    private String razorpayKeyId;

    @Value("${razorpay.key.secret}")
    private String razorpayKeySecret;

    @Value("${razorpay.currency:INR}")
    private String currency;

    public RazorpayPaymentService(RazorpayClient razorpayClient,
                                  RedisTemplate<String, Object> redisTemplate,
                                  BookingEventProducer eventProducer,
                                  CacheManager cacheManager,
                                  ObjectMapper objectMapper,
                                  UserRepository userRepository,
                                  ShowRepository showRepository,
                                  ShowSeatRepository showSeatRepository,
                                  BookingRepository bookingRepository) {
        this.razorpayClient = razorpayClient;
        this.redisTemplate = redisTemplate;
        this.eventProducer = eventProducer;
        this.cacheManager = cacheManager;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.showRepository = showRepository;
        this.showSeatRepository = showSeatRepository;
        this.bookingRepository = bookingRepository;
    }

    /**
     * Step 1: Lock seats + create Razorpay order.
     * Stores all pending booking details in Redis (TTL 10 min).
     */
    @Transactional
    public RazorpayOrderResponse createOrder(RazorpayOrderRequest request) throws RazorpayException {
        log.info("Creating Razorpay order for user={} show={} seats={}",
                request.getUserId(), request.getShowId(), request.getSeatIds());

        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Show show = showRepository.findById(request.getShowId())
                .orElseThrow(() -> new ResourceNotFoundException("Show not found"));

        // FIX: Use pessimistic lock to prevent two users booking the same seat simultaneously
        List<ShowSeat> selectedSeats = showSeatRepository.findByShowIdAndSeatIdInWithLock(
                request.getShowId(), request.getSeatIds());

        for (ShowSeat seat : selectedSeats) {
            if (seat.getStatus() != ShowSeatStatus.AVAILABLE) {
                throw new SeatUnavailableException("Seat " + seat.getSeat().getSeatNumber() + " is not available");
            }
            seat.setStatus(ShowSeatStatus.LOCKED);
        }
        showSeatRepository.saveAll(selectedSeats);

        double totalAmount = selectedSeats.stream().mapToDouble(ShowSeat::getPrice).sum();
        // Razorpay expects amount in paise (smallest currency unit)
        long amountInPaise = (long) (totalAmount * 100);

        String pendingBookingId = UUID.randomUUID().toString();

        JSONObject orderRequest = new JSONObject();
        orderRequest.put("amount", amountInPaise);
        orderRequest.put("currency", currency);
        orderRequest.put("receipt", pendingBookingId);
        orderRequest.put("payment_capture", 1);

        Order razorpayOrder = razorpayClient.orders.create(orderRequest);
        String razorpayOrderId = razorpayOrder.get("id");
        log.info("Razorpay order created: {} for pending booking: {}", razorpayOrderId, pendingBookingId);

        // Store pending booking in Redis (10 min TTL — window for user to complete payment)
        PendingBookingData pendingData = new PendingBookingData(
                pendingBookingId, razorpayOrderId,
                user.getId(), user.getEmail(), user.getName(),
                show.getId(), request.getSeatIds(),
                request.getPaymentMethod(), totalAmount
        );
        redisTemplate.opsForValue().set(
                PENDING_BOOKING_PREFIX + pendingBookingId,
                pendingData,
                Duration.ofMinutes(10)
        );

        return new RazorpayOrderResponse(
                razorpayOrderId, pendingBookingId, totalAmount, currency, razorpayKeyId, "created",
                "Order created. Complete payment within 10 minutes."
        );
    }

    /**
     * Step 2: Verify Razorpay payment signature, confirm booking.
     */
    @Transactional
    public BookingDto verifyAndConfirmPayment(PaymentVerificationRequest verifyRequest) {
        log.info("Verifying payment for pendingBookingId={} razorpayOrderId={}",
                verifyRequest.getPendingBookingId(), verifyRequest.getRazorpayOrderId());

        // 1. Signature verification (HMAC-SHA256)
        verifySignature(verifyRequest);

        // 2. Load pending data from Redis
        PendingBookingData pending = loadPendingBooking(verifyRequest.getPendingBookingId());

        // 3. Confirm entities
        User user = userRepository.findById(pending.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Show show = showRepository.findById(pending.getShowId())
                .orElseThrow(() -> new ResourceNotFoundException("Show not found"));

        List<ShowSeat> seats = showSeatRepository.findByShowIdAndSeatIdInWithLock(
                pending.getShowId(), pending.getSeatIds());

        // 4. Create Payment record
        Payment payment = new Payment();
        payment.setAmount(pending.getTotalAmount());
        payment.setPaymentTime(LocalDateTime.now());
        payment.setPaymentMethod(pending.getPaymentMethod());
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setTransactionId(verifyRequest.getRazorpayPaymentId());

        // 5. Create Booking record
        String bookingNumber = UUID.randomUUID().toString();
        Booking booking = new Booking();
        booking.setUser(user);
        booking.setShow(show);
        booking.setBookingTime(LocalDateTime.now());
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setTotalAmount(pending.getTotalAmount());
        booking.setBookingNumber(bookingNumber);
        booking.setPayment(payment);

        Booking savedBooking = bookingRepository.save(booking);

        // 6. Mark seats BOOKED
        seats.forEach(seat -> {
            seat.setStatus(ShowSeatStatus.BOOKED);
            seat.setBooking(savedBooking);
        });
        showSeatRepository.saveAll(seats);

        // 7. Evict seat cache so other users see updated availability
        evictSeatsCache(show.getId());

        // 8. Clean up Redis pending booking
        redisTemplate.delete(PENDING_BOOKING_PREFIX + verifyRequest.getPendingBookingId());

        log.info("Booking confirmed: {} with Razorpay payment: {}",
                bookingNumber, verifyRequest.getRazorpayPaymentId());

        // 9. Publish Kafka events
        BookingEvent bookingEvent = buildBookingEvent(savedBooking, seats, "BOOKING_CONFIRMED");
        eventProducer.publishBookingConfirmed(bookingEvent);

        PaymentEvent paymentEvent = buildPaymentEvent(savedBooking, verifyRequest, pending, "PAYMENT_SUCCESS");
        eventProducer.publishPaymentSuccess(paymentEvent);

        return mapToBookingDto(savedBooking, seats);
    }

    /**
     * Step 3: Handle payment failure — release locked seats.
     */
    @Transactional
    public void handlePaymentFailure(String pendingBookingId, String razorpayOrderId, String failureReason) {
        log.warn("Payment failed for pendingBookingId={} reason={}", pendingBookingId, failureReason);

        PendingBookingData pending = loadPendingBooking(pendingBookingId);

        List<ShowSeat> seats = showSeatRepository.findByShowIdAndSeatIdInWithLock(
                pending.getShowId(), pending.getSeatIds());
        seats.forEach(seat -> seat.setStatus(ShowSeatStatus.AVAILABLE));
        showSeatRepository.saveAll(seats);

        // Evict seat cache so freed seats show up immediately
        evictSeatsCache(pending.getShowId());

        redisTemplate.delete(PENDING_BOOKING_PREFIX + pendingBookingId);

        PaymentEvent event = new PaymentEvent();
        event.setRazorpayOrderId(razorpayOrderId);
        event.setTransactionId(UUID.randomUUID().toString());
        event.setEventType("PAYMENT_FAILED");
        event.setUserEmail(pending.getUserEmail());
        event.setUserName(pending.getUserName());
        event.setAmount(pending.getTotalAmount());
        event.setCurrency(currency);
        event.setFailureReason(failureReason);
        event.setEventTime(LocalDateTime.now());

        eventProducer.publishPaymentFailed(event);
        log.info("Released {} seats after payment failure for pendingBookingId={}", seats.size(), pendingBookingId);
    }

    // ---- Helpers ----

    private void verifySignature(PaymentVerificationRequest req) {
        try {
            String payload = req.getRazorpayOrderId() + "|" + req.getRazorpayPaymentId();
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(razorpayKeySecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String generatedSignature = HexFormat.of().formatHex(hash);

            if (!generatedSignature.equals(req.getRazorpaySignature())) {
                log.error("Signature mismatch for orderId={}", req.getRazorpayOrderId());
                throw new SecurityException("Payment signature verification failed");
            }
            log.debug("Payment signature verified for orderId={}", req.getRazorpayOrderId());
        } catch (SecurityException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Signature verification error: " + e.getMessage(), e);
        }
    }

    /**
     * FIX: The original code used "raw instanceof PendingBookingData" which ALWAYS fails.
     * When Jackson deserializes from Redis, it produces a LinkedHashMap, not the class itself.
     * ObjectMapper.convertValue() correctly converts that map into our PendingBookingData object.
     */
    private PendingBookingData loadPendingBooking(String pendingBookingId) {
        Object raw = redisTemplate.opsForValue().get(PENDING_BOOKING_PREFIX + pendingBookingId);
        if (raw == null) {
            throw new ResourceNotFoundException(
                    "Pending booking expired or not found. Please initiate booking again.");
        }
        try {
            return objectMapper.convertValue(raw, PendingBookingData.class);
        } catch (Exception e) {
            log.error("Failed to deserialize pending booking data for id={}: {}", pendingBookingId, e.getMessage());
            throw new RuntimeException("Invalid pending booking data in Redis", e);
        }
    }

    private void evictSeatsCache(Long showId) {
        Cache seatsCache = cacheManager.getCache("seats");
        if (seatsCache != null) {
            seatsCache.evict(showId);
            log.debug("Evicted seats cache for showId={}", showId);
        }
    }

    private BookingEvent buildBookingEvent(Booking booking, List<ShowSeat> seats, String eventType) {
        BookingEvent event = new BookingEvent();
        event.setBookingId(booking.getId());
        event.setBookingNumber(booking.getBookingNumber());
        event.setEventType(eventType);
        event.setUserId(booking.getUser().getId());
        event.setUserEmail(booking.getUser().getEmail());
        event.setUserName(booking.getUser().getName());
        event.setMovieTitle(booking.getShow().getMovie().getTitle());
        event.setTheaterName(booking.getShow().getScreen().getTheater().getName());
        event.setTheaterCity(booking.getShow().getScreen().getTheater().getCity());
        event.setScreenName(booking.getShow().getScreen().getName());
        event.setShowStartTime(booking.getShow().getStartTime());
        event.setSeatNumbers(seats.stream().map(s -> s.getSeat().getSeatNumber()).collect(Collectors.toList()));
        event.setTotalAmount(booking.getTotalAmount());
        event.setPaymentMethod(booking.getPayment() != null ? booking.getPayment().getPaymentMethod() : null);
        event.setTransactionId(booking.getPayment() != null ? booking.getPayment().getTransactionId() : null);
        event.setPaymentStatus(booking.getPayment() != null ? booking.getPayment().getStatus().name() : null);
        event.setEventTime(LocalDateTime.now());
        return event;
    }

    private PaymentEvent buildPaymentEvent(Booking booking, PaymentVerificationRequest verifyReq,
                                           PendingBookingData pending, String eventType) {
        PaymentEvent event = new PaymentEvent();
        event.setRazorpayOrderId(verifyReq.getRazorpayOrderId());
        event.setRazorpayPaymentId(verifyReq.getRazorpayPaymentId());
        event.setTransactionId(verifyReq.getRazorpayPaymentId());
        event.setEventType(eventType);
        event.setBookingId(booking.getId());
        event.setBookingNumber(booking.getBookingNumber());
        event.setUserEmail(pending.getUserEmail());
        event.setUserName(pending.getUserName());
        event.setAmount(pending.getTotalAmount());
        event.setCurrency(currency);
        event.setPaymentMethod(pending.getPaymentMethod());
        event.setEventTime(LocalDateTime.now());
        return event;
    }

    private BookingDto mapToBookingDto(Booking booking, List<ShowSeat> seats) {
        BookingDto dto = new BookingDto();
        dto.setId(booking.getId());
        dto.setBookingNumber(booking.getBookingNumber());
        dto.setBookingTime(booking.getBookingTime());
        dto.setStatus(booking.getStatus().name());
        dto.setTotalAmount(booking.getTotalAmount());

        UserDto userDto = new UserDto();
        userDto.setId(booking.getUser().getId());
        userDto.setName(booking.getUser().getName());
        userDto.setEmail(booking.getUser().getEmail());
        userDto.setPhoneNumber(booking.getUser().getPhoneNumber());
        dto.setUser(userDto);

        if (booking.getPayment() != null) {
            PaymentDto paymentDto = new PaymentDto();
            paymentDto.setId(booking.getPayment().getId());
            paymentDto.setAmount(booking.getPayment().getAmount());
            paymentDto.setPaymentMethod(booking.getPayment().getPaymentMethod());
            paymentDto.setPaymentTime(booking.getPayment().getPaymentTime());
            paymentDto.setStatus(booking.getPayment().getStatus().name());
            paymentDto.setTransactionId(booking.getPayment().getTransactionId());
            dto.setPayment(paymentDto);
        }
        return dto;
    }

    // ---- Inner class stored in Redis ----
    public static class PendingBookingData implements java.io.Serializable {
        private static final long serialVersionUID = 1L;

        private String pendingBookingId;
        private String razorpayOrderId;
        private Long userId;
        private String userEmail;
        private String userName;
        private Long showId;
        private List<Long> seatIds;
        private String paymentMethod;
        private Double totalAmount;

        public PendingBookingData() {}

        public PendingBookingData(String pendingBookingId, String razorpayOrderId,
                Long userId, String userEmail, String userName,
                Long showId, List<Long> seatIds, String paymentMethod, Double totalAmount) {
            this.pendingBookingId = pendingBookingId;
            this.razorpayOrderId = razorpayOrderId;
            this.userId = userId;
            this.userEmail = userEmail;
            this.userName = userName;
            this.showId = showId;
            this.seatIds = seatIds;
            this.paymentMethod = paymentMethod;
            this.totalAmount = totalAmount;
        }

        public String getPendingBookingId() { return pendingBookingId; }
        public String getRazorpayOrderId()  { return razorpayOrderId; }
        public Long getUserId()             { return userId; }
        public String getUserEmail()        { return userEmail; }
        public String getUserName()         { return userName; }
        public Long getShowId()             { return showId; }
        public List<Long> getSeatIds()      { return seatIds; }
        public String getPaymentMethod()    { return paymentMethod; }
        public Double getTotalAmount()      { return totalAmount; }

        // FIX: Setters are required for Jackson to deserialize from Redis (convertValue needs them)
        public void setPendingBookingId(String pendingBookingId) { this.pendingBookingId = pendingBookingId; }
        public void setRazorpayOrderId(String razorpayOrderId)   { this.razorpayOrderId = razorpayOrderId; }
        public void setUserId(Long userId)                       { this.userId = userId; }
        public void setUserEmail(String userEmail)               { this.userEmail = userEmail; }
        public void setUserName(String userName)                 { this.userName = userName; }
        public void setShowId(Long showId)                       { this.showId = showId; }
        public void setSeatIds(List<Long> seatIds)               { this.seatIds = seatIds; }
        public void setPaymentMethod(String paymentMethod)       { this.paymentMethod = paymentMethod; }
        public void setTotalAmount(Double totalAmount)           { this.totalAmount = totalAmount; }
    }
}
