package com.metaarch.cart.cart;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.metaarch.cart.exception.*;
import com.metaarch.sync.SyncAuthentication;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartOperations {
  private final CartRepository carts;
  private final CartService service;
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;
  public CartOperations(CartRepository carts, CartService service, JdbcTemplate jdbc, ObjectMapper mapper) {
    this.carts=carts; this.service=service; this.jdbc=jdbc; this.mapper=mapper;
  }
  @Transactional
  public CartResponse add(UUID id, String key, AddCartItemRequest request) {
    if (key == null || !key.matches("[A-Za-z0-9_-]{16,128}")) throw new IllegalArgumentException("A valid Idempotency-Key is required");
    carts.findLockedById(id).orElseThrow(() -> new ResourceNotFoundException("Cart not found"));
    String hash;
    try { hash=SyncAuthentication.digest(mapper.writeValueAsBytes(request)); }
    catch (Exception ex) { throw new IllegalArgumentException("Invalid cart request", ex); }
    var previous=jdbc.queryForList("SELECT request_hash FROM cart_mutation_requests WHERE cart_id=? AND request_key=?", id.toString(), key);
    if (!previous.isEmpty()) {
      if (!hash.equals(previous.get(0).get("request_hash"))) throw new ConflictException("Idempotency-Key already used for different cart content");
      return service.get(id);
    }
    CartResponse result=service.addItem(id, request);
    jdbc.update("INSERT INTO cart_mutation_requests(cart_id,request_key,request_hash) VALUES (?,?,?)", id.toString(), key, hash);
    return result;
  }
  @Transactional
  public CartResponse claim(UUID id, CheckoutCartRequest request) {
    Cart cart=carts.findLockedById(id).orElseThrow(() -> new ResourceNotFoundException("Cart not found"));
    var previous=jdbc.queryForList("SELECT request_hash FROM cart_checkout_claims WHERE cart_id=?", id.toString());
    if (!previous.isEmpty()) {
      // The order request hash also covers mutable checkout details such as the
      // delivery address. A retry may update those details after the cart was
      // claimed but before an order was committed. The order service serializes
      // creation and rejects a second order for this cart, so the cart claim can
      // safely be replayed when its store and item snapshot are unchanged.
      if (!matchesCheckoutSnapshot(cart, request)) throw new ConflictException("Cart is claimed by a different checkout");
      return CartResponse.from(cart);
    }
    if (cart.getStatus()!=CartStatus.ACTIVE) throw new InvalidCartStateException("Cart is not active");
    if (!matchesCheckoutSnapshot(cart, request)) {
      throw new ConflictException("Checkout items or store do not match the current cart");
    }
    jdbc.update("INSERT INTO cart_checkout_claims(cart_id,request_hash) VALUES (?,?)", id.toString(), request.requestHash());
    cart.setStatus(CartStatus.CHECKED_OUT);
    return CartResponse.from(cart);
  }

  private boolean matchesCheckoutSnapshot(Cart cart, CheckoutCartRequest request) {
    if (!cart.getStoreId().equals(request.storeId())) return false;
    try {
      var expected=aggregate(cart.getItems().stream().filter(i -> i.getStatus()==CartItemStatus.ACTIVE)
          .map(i -> new CheckoutCartRequest.Line(i.getProductId(),i.getVariantId(),i.getQuantity())).toList());
      return !expected.isEmpty() && expected.equals(aggregate(request.items()));
    } catch (IllegalArgumentException invalidLines) {
      return false;
    }
  }

  private Map<LineKey,Integer> aggregate(List<CheckoutCartRequest.Line> lines) {
    if (lines==null) throw new IllegalArgumentException("Missing checkout lines");
    var quantities=new HashMap<LineKey,Integer>();
    for (var line:lines) {
      if (line==null || line.productId()==null || line.quantity()==null || line.quantity()<1) throw new IllegalArgumentException("Invalid checkout line");
      var key=new LineKey(line.productId(),line.variantId());
      try { quantities.merge(key,line.quantity(),Math::addExact); }
      catch (ArithmeticException overflow) { throw new IllegalArgumentException("Checkout quantity is too large",overflow); }
    }
    return quantities;
  }
  private record LineKey(UUID productId,UUID variantId) { }
}
