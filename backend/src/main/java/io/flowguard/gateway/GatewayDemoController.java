package io.flowguard.gateway;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Demonstration gateway endpoints routed through the 10-step FLOWGUARD GatewayRequestProcessor.
 * Repeated requests enforce the matching Redis-backed distributed rate-limiting policy and return HTTP 429 when exceeded.
 */
@RestController
@RequestMapping("/gateway/v1")
public class GatewayDemoController {

    private final GatewayRequestProcessor processor;

    public GatewayDemoController(GatewayRequestProcessor processor) {
        this.processor = processor;
    }

    @RequestMapping(value = "/payments", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<Map<String, Object>> payments(
            @RequestParam(required = false) String userId,
            HttpServletRequest request) {
        return processor.process("/api/v1/payments", request, userId, null, false, false);
    }

    @RequestMapping(value = "/orders", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<Map<String, Object>> orders(
            @RequestParam(required = false) String userId,
            HttpServletRequest request) {
        return processor.process("/api/v1/orders", request, userId, null, false, false);
    }

    @GetMapping("/products")
    public ResponseEntity<Map<String, Object>> products(
            @RequestParam(required = false) String userId,
            HttpServletRequest request) {
        return processor.process("/api/v1/products", request, userId, null, false, false);
    }

    @PostMapping("/auth/login")
    public ResponseEntity<Map<String, Object>> authLogin(
            @RequestParam(required = false) String userId,
            HttpServletRequest request) {
        return processor.process("/api/v1/auth/login", request, userId, null, false, false);
    }

    @GetMapping("/analytics")
    public ResponseEntity<Map<String, Object>> analytics(
            @RequestParam(required = false) String userId,
            HttpServletRequest request) {
        return processor.process("/api/v1/analytics", request, userId, null, false, false);
    }

    @GetMapping("/users")
    public ResponseEntity<Map<String, Object>> users(
            @RequestParam(required = false) String userId,
            HttpServletRequest request) {
        return processor.process("/api/v1/users", request, userId, null, false, false);
    }
}
