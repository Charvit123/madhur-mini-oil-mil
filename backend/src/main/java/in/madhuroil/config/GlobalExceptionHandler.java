package in.madhuroil.config;

import in.madhuroil.payment.RazorpayService.PaymentGatewayException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Turns the two failure shapes the storefront actually needs to explain into
 * a JSON {"message": "..."} body (lib/order.ts reads exactly that field):
 *  - bean-validation failures on a request body (e.g. a bad phone number)
 *  - Razorpay being unreachable / rejecting a request / not configured
 * Everything else keeps Spring's default handling — ResponseStatusException
 * reasons reach the browser via server.error.include-message in application.yml.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> validation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map((FieldError f) -> f.getField() + " " + (f.getDefaultMessage() == null ? "is invalid" : f.getDefaultMessage()))
                .collect(Collectors.joining("; "));
        return ResponseEntity.badRequest().body(Map.of("status", 400, "message", message.isBlank() ? "Invalid request" : message));
    }

    @ExceptionHandler(PaymentGatewayException.class)
    public ResponseEntity<Map<String, Object>> gateway(PaymentGatewayException e) {
        // Full detail (including Razorpay's own error body) goes to the log only.
        log.error("Payment gateway problem: {}", e.getMessage(), e.getCause());
        boolean notConfigured = e.getCause() == null && e.getMessage() != null && e.getMessage().contains("not set up");
        HttpStatus status = notConfigured ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
        String message = notConfigured
                ? "Online payment isn't available right now. Please choose cash on delivery or try again later."
                : "We couldn't reach the payment gateway. Nothing has been charged — please try again in a moment.";
        return ResponseEntity.status(status).body(Map.of("status", status.value(), "message", message));
    }
}
