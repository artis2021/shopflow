package com.shopflow.checkout;

import com.shopflow.saga.CheckoutSaga;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/checkout")
@Tag(name = "Checkout", description = "One-shot checkout orchestrated as a saga with compensation")
public class CheckoutController {

    private final CheckoutSaga checkoutSaga;

    public CheckoutController(CheckoutSaga checkoutSaga) {
        this.checkoutSaga = checkoutSaga;
    }

    @PostMapping
    @Operation(summary = "Reserve stock, take payment, and confirm the order in one saga")
    public CheckoutResponse checkout(@Valid @RequestBody CheckoutRequest request) {
        return checkoutSaga.checkout(request);
    }
}
