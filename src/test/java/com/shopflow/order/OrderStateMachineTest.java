package com.shopflow.order;

import com.shopflow.common.exception.IllegalOrderStateTransitionException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit tests for the guarded order state machine. No Spring context needed. */
class OrderStateMachineTest {

    @Test
    void allowsTheLegalTransitions() {
        assertThat(OrderStateMachine.canTransition(OrderStatus.CREATED, OrderStatus.PAID)).isTrue();
        assertThat(OrderStateMachine.canTransition(OrderStatus.CREATED, OrderStatus.CANCELLED)).isTrue();
        assertThat(OrderStateMachine.canTransition(OrderStatus.PAID, OrderStatus.FULFILLED)).isTrue();
        assertThat(OrderStateMachine.canTransition(OrderStatus.PAID, OrderStatus.CANCELLED)).isTrue();
    }

    @Test
    void rejectsPayingAnAlreadyPaidOrder() {
        assertThatThrownBy(() -> OrderStateMachine.assertCanTransition(OrderStatus.PAID, OrderStatus.PAID))
                .isInstanceOf(IllegalOrderStateTransitionException.class)
                .hasMessageContaining("PAID");
    }

    @Test
    void rejectsPayingACancelledOrder() {
        assertThatThrownBy(() -> OrderStateMachine.assertCanTransition(OrderStatus.CANCELLED, OrderStatus.PAID))
                .isInstanceOf(IllegalOrderStateTransitionException.class);
    }

    @Test
    void rejectsTransitionsOutOfTerminalStates() {
        assertThat(OrderStateMachine.canTransition(OrderStatus.FULFILLED, OrderStatus.CANCELLED)).isFalse();
        assertThat(OrderStateMachine.canTransition(OrderStatus.CANCELLED, OrderStatus.FULFILLED)).isFalse();
    }

    @Test
    void appliesLegalTransitionOnEntity() {
        Order order = new Order(1L);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
        assertThatCode(() -> order.transitionTo(OrderStatus.PAID)).doesNotThrowAnyException();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    }
}
