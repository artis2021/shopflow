package com.shopflow.saga;

import com.shopflow.AbstractIntegrationTest;
import com.shopflow.checkout.CheckoutRequest;
import com.shopflow.order.Order;
import com.shopflow.order.OrderRepository;
import com.shopflow.order.OrderStatus;
import com.shopflow.order.dto.CreateOrderRequest;
import com.shopflow.payment.PaymentDeclinedException;
import com.shopflow.payment.PaymentGateway;
import com.shopflow.product.Product;
import com.shopflow.product.ProductRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Drives the checkout saga's failure path: payment fails after stock is
 * reserved, so the compensation must release the stock and leave no order PAID.
 */
class CheckoutSagaCompensationIT extends AbstractIntegrationTest {

    private static final long UNIQUE_USER = 999_001L;

    @MockBean
    private PaymentGateway paymentGateway;

    @Autowired
    private CheckoutSaga checkoutSaga;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Test
    void paymentFailureAfterReservationReleasesStockAndLeavesNoOrderPaid() {
        int initialStock = 5;
        int quantity = 3;
        Product product = productRepository.save(
                new Product("SKU-SAGA-" + System.nanoTime(), "Saga Product", 1500L, initialStock));

        // The processor declines the charge after stock has been reserved.
        Mockito.doThrow(new PaymentDeclinedException("card declined"))
                .when(paymentGateway).authorize(Mockito.anyLong(), Mockito.anyString());

        CheckoutRequest request = new CheckoutRequest(
                UNIQUE_USER,
                List.of(new CreateOrderRequest.Item(product.getId(), quantity)),
                "saga-key-" + System.nanoTime());

        assertThatThrownBy(() -> checkoutSaga.checkout(request))
                .isInstanceOf(PaymentDeclinedException.class);

        // Compensation released the reserved units.
        int finalStock = productRepository.findById(product.getId()).orElseThrow().getStock();
        assertThat(finalStock).isEqualTo(initialStock);

        // No order for this checkout is left PAID; the created order was cancelled.
        List<Order> ordersForUser = orderRepository.findAll().stream()
                .filter(o -> o.getUserId().equals(UNIQUE_USER))
                .toList();
        assertThat(ordersForUser).isNotEmpty();
        assertThat(ordersForUser).allMatch(o -> o.getStatus() == OrderStatus.CANCELLED);
        assertThat(ordersForUser).noneMatch(o -> o.getStatus() == OrderStatus.PAID);
    }
}
