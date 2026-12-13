package com.saiteja.orders.web;

import com.saiteja.orders.order.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.security.Principal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
    private final OrderService service;
    public OrderController(OrderService service) { this.service = service; }
    public record CreateOrder(@NotBlank @Pattern(regexp="[A-Z0-9_-]{1,64}") String sku,
                              @Min(1) @Max(1000) int quantity) { }
    @PostMapping
    public ResponseEntity<Order> create(Principal principal,
        @RequestHeader("Idempotency-Key") @Pattern(regexp="[A-Za-z0-9._-]{1,128}") String key,
        @Valid @RequestBody CreateOrder request) {
        var result = service.create(principal.getName(),key,request.sku(),request.quantity());
        return result.replay() ? ResponseEntity.ok().header("Idempotent-Replay","true").body(result.order())
            : ResponseEntity.created(URI.create("/api/v1/orders/"+result.order().id())).body(result.order());
    }
    @GetMapping("/{id}")
    public Order get(Principal principal,@PathVariable UUID id) { return service.get(principal.getName(),id); }
    @GetMapping
    public List<Order> list(Principal principal,@RequestParam(defaultValue="0") @Min(0) @Max(10000) int page,
        @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) { return service.list(principal.getName(),page,size); }
    @PostMapping("/{id}/confirm")
    public Order confirm(Principal principal,@PathVariable UUID id) { return service.transition(principal.getName(),id,OrderStatus.CONFIRMED); }
    @PostMapping("/{id}/cancel")
    public Order cancel(Principal principal,@PathVariable UUID id) { return service.transition(principal.getName(),id,OrderStatus.CANCELLED); }
}
