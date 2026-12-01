package com.ebike.dto.cart;

/** One cart line stored in a guest session or an account cart: bike, colour and quantity. Prices are never stored. */
public record CartLine(Long id, Long variantId, Integer quantity, String slug) implements java.io.Serializable {
}
