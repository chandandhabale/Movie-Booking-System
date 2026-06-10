package com.cfs.bms.notification;

import com.cfs.bms.event.BookingEvent;
import com.cfs.bms.event.PaymentEvent;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;

@Service
public class EmailNotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String fromEmail;

    public EmailNotificationService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @Async
    public void sendBookingConfirmation(BookingEvent event) {
        String subject = "🎬 Booking Confirmed - " + event.getMovieTitle();
        String html = buildBookingConfirmedHtml(event);
        sendEmail(event.getUserEmail(), subject, html);
    }

    @Async
    public void sendBookingCancellation(BookingEvent event) {
        String subject = "❌ Booking Cancelled - " + event.getMovieTitle();
        String html = buildBookingCancelledHtml(event);
        sendEmail(event.getUserEmail(), subject, html);
    }

    @Async
    public void sendPaymentSuccess(PaymentEvent event) {
        String subject = "✅ Payment Successful - ₹" + event.getAmount();
        String html = buildPaymentSuccessHtml(event);
        sendEmail(event.getUserEmail(), subject, html);
    }

    @Async
    public void sendPaymentFailure(PaymentEvent event) {
        String subject = "⚠️ Payment Failed - Booking Attempt";
        String html = buildPaymentFailedHtml(event);
        sendEmail(event.getUserEmail(), subject, html);
    }

    private void sendEmail(String to, String subject, String htmlContent) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromEmail);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);
            mailSender.send(message);
            log.info("Email sent successfully to: {} subject: {}", to, subject);
        } catch (MessagingException e) {
            log.error("Failed to send email to: {} - {}", to, e.getMessage());
        }
    }

    // ---- HTML builders ----

    private String buildBookingConfirmedHtml(BookingEvent event) {
        String seats = String.join(", ", event.getSeatNumbers());
        return """
            <div style="font-family:Arial,sans-serif;max-width:600px;margin:0 auto;background:#f9f9f9;border-radius:8px;overflow:hidden;">
              <div style="background:#e50914;padding:20px;text-align:center;">
                <h1 style="color:#fff;margin:0;">🎬 BookMyShow</h1>
              </div>
              <div style="padding:24px;">
                <h2 style="color:#333;">Booking Confirmed! 🎉</h2>
                <p>Hi <strong>%s</strong>, your booking is confirmed.</p>
                <table style="width:100%%;border-collapse:collapse;margin:16px 0;">
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Booking #</td><td style="padding:8px;">%s</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Movie</td><td style="padding:8px;">%s</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Theater</td><td style="padding:8px;">%s, %s</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Screen</td><td style="padding:8px;">%s</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Show Time</td><td style="padding:8px;">%s</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Seats</td><td style="padding:8px;">%s</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Amount Paid</td><td style="padding:8px;color:green;font-weight:bold;">₹%.2f</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Transaction ID</td><td style="padding:8px;font-size:12px;">%s</td></tr>
                </table>
                <p style="color:#666;font-size:13px;">Please carry a valid ID proof. Enjoy the movie! 🍿</p>
              </div>
              <div style="background:#333;color:#aaa;text-align:center;padding:12px;font-size:12px;">© BookMyShow. All rights reserved.</div>
            </div>
            """.formatted(
                event.getUserName(), event.getBookingNumber(), event.getMovieTitle(),
                event.getTheaterName(), event.getTheaterCity(), event.getScreenName(),
                event.getShowStartTime() != null ? event.getShowStartTime().format(FORMATTER) : "N/A",
                seats, event.getTotalAmount(), event.getTransactionId()
        );
    }

    private String buildBookingCancelledHtml(BookingEvent event) {
        return """
            <div style="font-family:Arial,sans-serif;max-width:600px;margin:0 auto;background:#f9f9f9;border-radius:8px;overflow:hidden;">
              <div style="background:#e50914;padding:20px;text-align:center;">
                <h1 style="color:#fff;margin:0;">🎬 BookMyShow</h1>
              </div>
              <div style="padding:24px;">
                <h2 style="color:#333;">Booking Cancelled</h2>
                <p>Hi <strong>%s</strong>, your booking has been cancelled.</p>
                <table style="width:100%%;border-collapse:collapse;margin:16px 0;">
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Booking #</td><td style="padding:8px;">%s</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Movie</td><td style="padding:8px;">%s</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Show Time</td><td style="padding:8px;">%s</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Refund Amount</td><td style="padding:8px;color:green;font-weight:bold;">₹%.2f</td></tr>
                </table>
                <p style="color:#666;font-size:13px;">Refund will be processed to your original payment method within 5-7 business days.</p>
              </div>
              <div style="background:#333;color:#aaa;text-align:center;padding:12px;font-size:12px;">© BookMyShow. All rights reserved.</div>
            </div>
            """.formatted(
                event.getUserName(), event.getBookingNumber(), event.getMovieTitle(),
                event.getShowStartTime() != null ? event.getShowStartTime().format(FORMATTER) : "N/A",
                event.getTotalAmount()
        );
    }

    private String buildPaymentSuccessHtml(PaymentEvent event) {
        return """
            <div style="font-family:Arial,sans-serif;max-width:600px;margin:0 auto;background:#f9f9f9;border-radius:8px;overflow:hidden;">
              <div style="background:#28a745;padding:20px;text-align:center;">
                <h1 style="color:#fff;margin:0;">✅ Payment Successful</h1>
              </div>
              <div style="padding:24px;">
                <p>Hi <strong>%s</strong>, your payment was successful!</p>
                <table style="width:100%%;border-collapse:collapse;margin:16px 0;">
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Amount</td><td style="padding:8px;color:green;font-weight:bold;">₹%.2f</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Razorpay Payment ID</td><td style="padding:8px;font-size:12px;">%s</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Booking #</td><td style="padding:8px;">%s</td></tr>
                </table>
              </div>
              <div style="background:#333;color:#aaa;text-align:center;padding:12px;font-size:12px;">© BookMyShow. All rights reserved.</div>
            </div>
            """.formatted(
                event.getUserName(), event.getAmount(),
                event.getRazorpayPaymentId() != null ? event.getRazorpayPaymentId() : event.getTransactionId(),
                event.getBookingNumber()
        );
    }

    private String buildPaymentFailedHtml(PaymentEvent event) {
        return """
            <div style="font-family:Arial,sans-serif;max-width:600px;margin:0 auto;background:#f9f9f9;border-radius:8px;overflow:hidden;">
              <div style="background:#dc3545;padding:20px;text-align:center;">
                <h1 style="color:#fff;margin:0;">⚠️ Payment Failed</h1>
              </div>
              <div style="padding:24px;">
                <p>Hi <strong>%s</strong>, unfortunately your payment could not be processed.</p>
                <table style="width:100%%;border-collapse:collapse;margin:16px 0;">
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Amount</td><td style="padding:8px;">₹%.2f</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Reason</td><td style="padding:8px;color:red;">%s</td></tr>
                  <tr><td style="padding:8px;background:#f0f0f0;font-weight:bold;">Razorpay Order ID</td><td style="padding:8px;font-size:12px;">%s</td></tr>
                </table>
                <p style="color:#666;font-size:13px;">Please try again. Your seats have been released.</p>
              </div>
              <div style="background:#333;color:#aaa;text-align:center;padding:12px;font-size:12px;">© BookMyShow. All rights reserved.</div>
            </div>
            """.formatted(
                event.getUserName(), event.getAmount(),
                event.getFailureReason() != null ? event.getFailureReason() : "Unknown error",
                event.getRazorpayOrderId()
        );
    }
}
