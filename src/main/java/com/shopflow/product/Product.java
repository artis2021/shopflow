package com.shopflow.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * A catalog product.
 *
 * <p>Money is stored as an integer number of cents ({@code priceCents}); the code
 * never uses {@code double} or {@code float} for money to avoid rounding drift.
 *
 * <p>The {@link Version} field is the mechanism behind the never-oversell
 * invariant. Every UPDATE carries the version the row was read at; if a
 * concurrent transaction already advanced it, this write fails and the caller
 * retries against fresh stock.
 */
@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String sku;

    @Column(nullable = false)
    private String name;

    @Column(name = "price_cents", nullable = false)
    private long priceCents;

    @Column(nullable = false)
    private int stock;

    @Version
    @Column(nullable = false)
    private long version;

    protected Product() {
        // required by JPA
    }

    public Product(String sku, String name, long priceCents, int stock) {
        this.sku = sku;
        this.name = name;
        this.priceCents = priceCents;
        this.stock = stock;
    }

    /**
     * Reserves {@code quantity} units, enforcing that stock never goes negative.
     *
     * @throws IllegalArgumentException if there is not enough stock; callers that
     *         surface a 409 should check {@link #hasStock(int)} first
     */
    public void decrementStock(int quantity) {
        if (quantity > stock) {
            throw new IllegalArgumentException(
                    "Cannot reserve " + quantity + " units; only " + stock + " in stock");
        }
        stock -= quantity;
    }

    /** Returns reserved units to the catalog, for example after a cancellation. */
    public void incrementStock(int quantity) {
        stock += quantity;
    }

    public boolean hasStock(int quantity) {
        return stock >= quantity;
    }

    public Long getId() {
        return id;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public long getPriceCents() {
        return priceCents;
    }

    public void setPriceCents(long priceCents) {
        this.priceCents = priceCents;
    }

    public int getStock() {
        return stock;
    }

    public void setStock(int stock) {
        this.stock = stock;
    }

    public long getVersion() {
        return version;
    }
}
