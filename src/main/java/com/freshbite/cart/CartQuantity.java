package com.freshbite.cart;

/**
 * One dish's numbers in the visitor's cart, handed to the menu so each card can show "− [n] +"
 * (007 data-model.md "Card quantity"). A plain carrier: the rules that produce these numbers live
 * in {@link CartService}.
 *
 * @param quantity    how many are in the cart (1-20)
 * @param maxQuantity how far + may go: {@link CartLineView#maxQuantity()}
 */
public record CartQuantity(int quantity, int maxQuantity) {
}
