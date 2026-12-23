package in.madhuroil.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * A plain RestClient talking to Razorpay's REST API directly, instead of the
 * official razorpay-java SDK. See RazorpayService for why: the SDK's exact
 * method/field names (Orders vs orders, capitalisation, etc.) have shifted
 * across releases in ways that are hard to pin down without compiling
 * against the real jar, so this only depends on Razorpay's public HTTP
 * contract (https://razorpay.com/docs/api/orders/create), which is stable.
 */
@Configuration
public class RazorpayConfig {

    @Bean
    public RestClient razorpayRestClient(
            @Value("${app.razorpay.key-id}") String keyId,
            @Value("${app.razorpay.key-secret}") String keySecret,
            @Value("${app.razorpay.base-url:https://api.razorpay.com/v1}") String baseUrl) {
        String credentials = keyId + ":" + keySecret;
        String basicAuth = "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        // Timeouts matter here: createOrder runs inside OrderService's
        // transaction with stock already reserved, so a hung connection to
        // Razorpay would otherwise hold a DB connection and that stock
        // indefinitely instead of failing the request fast.
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(5_000);
        requestFactory.setReadTimeout(20_000);
        return RestClient.builder()
                .requestFactory(requestFactory)
                // Always https://api.razorpay.com/v1 in real use. Overridable
                // (RAZORPAY_BASE_URL) only so the payment flow can be tested
                // against a local stand-in server without real keys.
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", basicAuth)
                .build();
    }
}
