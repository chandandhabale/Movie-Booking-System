package com.cfs.bms.service;

import com.cfs.bms.dto.*;
import com.cfs.bms.event.BookingEvent;
import com.cfs.bms.exception.ResourceNotFoundException;
import com.cfs.bms.exception.SeatUnavailableException;
import com.cfs.bms.kafka.BookingEventProducer;
import com.cfs.bms.model.*;
import com.cfs.bms.repository.*;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final UserRepository userRepository;
    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;
    private final BookingRepository bookingRepository;
    private final BookingEventProducer eventProducer;
    private final CacheManager cacheManager;

    public BookingService(UserRepository userRepository, ShowRepository showRepository,
                          ShowSeatRepository showSeatRepository, BookingRepository bookingRepository,
                          BookingEventProducer eventProducer, CacheManager cacheManager) {
        this.userRepository = userRepository;
        this.showRepository = showRepository;
        this.showSeatRepository = showSeatRepository;
        this.bookingRepository = bookingRepository;
        this.eventProducer = eventProducer;
        this.cacheManager = cacheManager;
    }

    @Transactional
    public BookingDto createBooking(BookingRequestDto bookingRequest) {
        log.info("Creating booking for user={} show={} seats={}",
                bookingRequest.getUserId(), bookingRequest.getShowId(), bookingRequest.getSeatIds());

        User user = userRepository.findById(bookingRequest.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User Not Found"));
        Show show = showRepository.findById(bookingRequest.getShowId())
                .orElseThrow(() -> new ResourceNotFoundException("Show Not Found"));

        // FIX: Use pessimistic lock query to prevent race conditions.
        // This places a DB-level lock so two users cannot book the same seat simultaneously.
        List<ShowSeat> selectedSeats = showSeatRepository.findByShowIdAndSeatIdInWithLock(
                bookingRequest.getShowId(), bookingRequest.getSeatIds());

        for (ShowSeat seat : selectedSeats) {
            if (seat.getStatus() != ShowSeatStatus.AVAILABLE) {
                throw new SeatUnavailableException("Seat " + seat.getSeat().getSeatNumber() + " is not available");
            }
            seat.setStatus(ShowSeatStatus.LOCKED);
        }
        showSeatRepository.saveAll(selectedSeats);

        Double totalAmount = selectedSeats.stream().mapToDouble(ShowSeat::getPrice).sum();

        Payment payment = new Payment();
        payment.setAmount(totalAmount);
        payment.setPaymentTime(LocalDateTime.now());
        payment.setPaymentMethod(bookingRequest.getPaymentMethod());
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setTransactionId(UUID.randomUUID().toString());

        Booking booking = new Booking();
        booking.setUser(user);
        booking.setShow(show);
        booking.setBookingTime(LocalDateTime.now());
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setTotalAmount(totalAmount);
        booking.setBookingNumber(UUID.randomUUID().toString());
        booking.setPayment(payment);

        Booking savedBooking = bookingRepository.save(booking);

        selectedSeats.forEach(seat -> {
            seat.setStatus(ShowSeatStatus.BOOKED);
            seat.setBooking(savedBooking);
        });
        showSeatRepository.saveAll(selectedSeats);

        // FIX: Evict the seats cache so other users see the updated availability immediately
        evictSeatsCache(show.getId());

        log.info("Booking confirmed: {}", savedBooking.getBookingNumber());

        try {
            BookingEvent event = buildBookingEvent(savedBooking, selectedSeats, "BOOKING_CONFIRMED");
            eventProducer.publishBookingConfirmed(event);
        } catch (Exception e) {
            log.error("Failed to publish booking confirmed event: {}", e.getMessage());
        }

        return mapToBookingDto(savedBooking, selectedSeats);
    }

    public BookingDto getBookingById(Long id) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking Not Found"));
        List<ShowSeat> seats = showSeatRepository.findByBooking(booking);
        return mapToBookingDto(booking, seats);
    }

    public BookingDto getBookingByNumber(String bookingNumber) {
        Booking booking = bookingRepository.findByBookingNumber(bookingNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Booking Not Found"));
        List<ShowSeat> seats = showSeatRepository.findByBooking(booking);
        return mapToBookingDto(booking, seats);
    }

    public List<BookingDto> getBookingByUserId(Long userId) {
        return bookingRepository.findByUserId(userId).stream()
                .map(b -> mapToBookingDto(b, showSeatRepository.findByBooking(b)))
                .collect(Collectors.toList());
    }

    @Transactional
    public BookingDto cancelBooking(Long id) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking Not Found"));

        booking.setStatus(BookingStatus.CANCELLED);

        List<ShowSeat> seats = showSeatRepository.findByBooking(booking);
        seats.forEach(seat -> {
            seat.setStatus(ShowSeatStatus.AVAILABLE);
            seat.setBooking(null);
        });

        if (booking.getPayment() != null) {
            booking.getPayment().setStatus(PaymentStatus.REFUNDED);
        }

        Booking updated = bookingRepository.save(booking);
        showSeatRepository.saveAll(seats);

        // FIX: When seats are freed, clear the cache so other users can see them immediately.
        // Without this, the old "unavailable" data would stay in cache for up to 5 minutes.
        evictSeatsCache(booking.getShow().getId());

        log.info("Booking cancelled: {}", updated.getBookingNumber());

        try {
            BookingEvent event = buildBookingEvent(updated, seats, "BOOKING_CANCELLED");
            eventProducer.publishBookingCancelled(event);
        } catch (Exception e) {
            log.error("Failed to publish booking cancelled event: {}", e.getMessage());
        }

        return mapToBookingDto(updated, seats);
    }

    public List<BookingDto> getBookingsByShowId(Long showId) {
        return bookingRepository.findByShowId(showId).stream()
                .map(b -> mapToBookingDto(b, showSeatRepository.findByBooking(b)))
                .collect(Collectors.toList());
    }

    // ---- cache helper ----
    private void evictSeatsCache(Long showId) {
        Cache seatsCache = cacheManager.getCache("seats");
        if (seatsCache != null) {
            seatsCache.evict(showId);
            log.debug("Evicted seats cache for showId={}", showId);
        }
    }

    // ---- event builder ----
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
        if (booking.getPayment() != null) {
            event.setPaymentMethod(booking.getPayment().getPaymentMethod());
            event.setTransactionId(booking.getPayment().getTransactionId());
            event.setPaymentStatus(booking.getPayment().getStatus().name());
        }
        event.setEventTime(LocalDateTime.now());
        return event;
    }

    // ---- DTO mapper ----
    private BookingDto mapToBookingDto(Booking booking, List<ShowSeat> seats) {
        BookingDto bookingDto = new BookingDto();
        bookingDto.setId(booking.getId());
        bookingDto.setBookingNumber(booking.getBookingNumber());
        bookingDto.setBookingTime(booking.getBookingTime());
        bookingDto.setStatus(booking.getStatus().name());
        bookingDto.setTotalAmount(booking.getTotalAmount());

        UserDto userDto = new UserDto();
        userDto.setId(booking.getUser().getId());
        userDto.setName(booking.getUser().getName());
        userDto.setEmail(booking.getUser().getEmail());
        userDto.setPhoneNumber(booking.getUser().getPhoneNumber());
        bookingDto.setUser(userDto);

        ShowDto showDto = new ShowDto();
        showDto.setId(booking.getShow().getId());
        showDto.setStartTime(booking.getShow().getStartTime());
        showDto.setEndTime(booking.getShow().getEndTime());

        MovieDto movieDto = new MovieDto();
        movieDto.setId(booking.getShow().getMovie().getId());
        movieDto.setTitle(booking.getShow().getMovie().getTitle());
        movieDto.setDescription(booking.getShow().getMovie().getDescription());
        movieDto.setLanguage(booking.getShow().getMovie().getLanguage());
        movieDto.setGenre(booking.getShow().getMovie().getGenre());
        movieDto.setDurationMins(booking.getShow().getMovie().getDurationMins());
        movieDto.setReleaseDate(booking.getShow().getMovie().getReleaseDate());
        movieDto.setPosterUrl(booking.getShow().getMovie().getPosterUrl());
        showDto.setMovie(movieDto);

        ScreenDto screenDto = new ScreenDto();
        screenDto.setId(booking.getShow().getScreen().getId());
        screenDto.setName(booking.getShow().getScreen().getName());
        screenDto.setTotalSeats(booking.getShow().getScreen().getTotalSeats());

        TheaterDto theaterDto = new TheaterDto();
        theaterDto.setId(booking.getShow().getScreen().getTheater().getId());
        theaterDto.setName(booking.getShow().getScreen().getTheater().getName());
        theaterDto.setAddress(booking.getShow().getScreen().getTheater().getAddress());
        theaterDto.setCity(booking.getShow().getScreen().getTheater().getCity());
        theaterDto.setTotalScreens(booking.getShow().getScreen().getTheater().getTotalScreens());

        screenDto.setTheater(theaterDto);
        showDto.setScreen(screenDto);
        bookingDto.setShow(showDto);

        List<ShowSeatDto> seatDtos = seats.stream().map(seat -> {
            ShowSeatDto seatDto = new ShowSeatDto();
            seatDto.setId(seat.getId());
            seatDto.setStatus(seat.getStatus().name());
            seatDto.setPrice(seat.getPrice());
            SeatDto baseSeatDto = new SeatDto();
            baseSeatDto.setId(seat.getSeat().getId());
            baseSeatDto.setSeatNumber(seat.getSeat().getSeatNumber());
            baseSeatDto.setSeatType(seat.getSeat().getSeatType());
            baseSeatDto.setBasePrice(seat.getSeat().getBasePrice());
            seatDto.setSeat(baseSeatDto);
            return seatDto;
        }).collect(Collectors.toList());
        bookingDto.setSeats(seatDtos);

        if (booking.getPayment() != null) {
            PaymentDto paymentDto = new PaymentDto();
            paymentDto.setId(booking.getPayment().getId());
            paymentDto.setAmount(booking.getPayment().getAmount());
            paymentDto.setPaymentMethod(booking.getPayment().getPaymentMethod());
            paymentDto.setPaymentTime(booking.getPayment().getPaymentTime());
            paymentDto.setStatus(booking.getPayment().getStatus().name());
            paymentDto.setTransactionId(booking.getPayment().getTransactionId());
            bookingDto.setPayment(paymentDto);
        }
        return bookingDto;
    }
}
