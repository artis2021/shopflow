package com.shopflow.order;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * A customer order. The {@code totalCents} field is money as integer cents.
 *
 * <p>State changes go through {@link #transitionTo} which delegates to
 * {@link OrderStateMachine}, so the entity can never hold an illegally reached
 * status.
 */
@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(name = "total_cents", nullable = false)
    private long totalCents;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private long version;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    protected Order() {
        // required by JPA
    }

    public Order(Long userId) {
        this.userId = userId;
        this.status = OrderStatus.CREATED;
        this.createdAt = Instant.now();
        this.totalCents = 0L;
    }

    public void addItem(OrderItem item) {
        item.setOrder(this);
        items.add(item);
        totalCents += item.getLineTotalCents();
    }

    /** Applies a validated lifecycle transition to this order. */
    public void transitionTo(OrderStatus target) {
        OrderStateMachine.assertCanTransition(this.status, target);
        this.status = target;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public long getTotalCents() {
        return totalCents;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public long getVersion() {
        return version;
    }

    public List<OrderItem> getItems() {
        return items;
    }
}
