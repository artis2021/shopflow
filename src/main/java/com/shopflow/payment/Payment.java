package com.shopflow.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * A payment against an order. Money is stored as integer cents.
 *
 * <p>The {@code idempotencyKey} carries a UNIQUE constraint. That database
 * constraint, not application checking alone, is what guarantees the
 * never-double-charge invariant: two concurrent requests with the same key race
 * to INSERT, exactly one wins, and the loser reads back the winner's row.
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "idempotency_key", nullable = false, unique = true)
    private String idempotencyKey;

    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Payment() {
        // required by JPA
    }

    public Payment(Long orderId, String idempotencyKey, long amountCents, PaymentStatus status) {
        this.orderId = orderId;
        this.idempotencyKey = idempotencyKey;
        this.amountCents = amountCents;
        this.status = status;
        // Truncate to microseconds so the in-memory value matches what Postgres
        // stores and reads back; otherwise a re-read row compares unequal to this
        // one on the sub-microsecond nanos that the database drops.
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    /** Reverses a recorded payment as part of a saga compensation. */
    public void markVoided() {
        this.status = PaymentStatus.VOIDED;
    }

    public Long getId() {
        return id;
    }

    public Long getOrderId() {
        return orderId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public long getAmountCents() {
        return amountCents;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
