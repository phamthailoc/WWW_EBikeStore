package com.ebike.controller.cart;

import com.ebike.dto.cart.CartLine;
import com.ebike.service.cart.CartService;
import org.springframework.security.core.Authentication;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Guest session cart or the database cart of the authenticated account. */
@RestController
@RequestMapping("/api/v1/cart")
public class CartController {
    private final CartService cart;

    private final com.fasterxml.jackson.databind.ObjectMapper mapper;

    public CartController(CartService cart, com.fasterxml.jackson.databind.ObjectMapper mapper) {
        this.cart = cart;
        this.mapper = mapper;
    }

    // Reading a cart never starts a session; only a guest PUT needs one.
    @GetMapping
    public org.springframework.http.ResponseEntity<List<CartLine>> get(HttpServletRequest request, Authentication authentication) {
        return org.springframework.http.ResponseEntity.ok().header("X-Cart-Owner", CartService.ownerKey(authentication))
            .body(cart.read(request.getSession(false), authentication));
    }

    /** A cart of 20 lines is well under 4 KB: at most 8 KB of the body is read, and anything longer is refused before it is parsed. */
    static final int MAX_BODY_BYTES = 8192;

    @PutMapping(consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    public List<CartLine> replace(HttpServletRequest request, Authentication authentication) throws java.io.IOException {
        String expectedOwner = request.getHeader("X-Cart-Owner");
        if (expectedOwner != null && !expectedOwner.equals(CartService.ownerKey(authentication))) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.CONFLICT,
                "Tài khoản đã thay đổi. Giỏ hàng sẽ được tải lại; vui lòng thử thao tác một lần nữa.");
        }
        if (request.getContentLengthLong() > MAX_BODY_BYTES) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Dữ liệu giỏ hàng quá lớn.");
        }
        byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Dữ liệu giỏ hàng quá lớn.");
        }
        List<CartLine> lines;
        try {
            lines = mapper.readValue(body, new com.fasterxml.jackson.core.type.TypeReference<List<CartLine>>() { });
        } catch (java.io.IOException exception) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "Giỏ hàng không hợp lệ.");
        }
        if (lines == null) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "Giỏ hàng không hợp lệ.");
        }
        HttpSession session = request.getSession(!CartService.isSignedIn(authentication));
        return cart.replace(session, lines, authentication);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(HttpServletRequest request, Authentication authentication) {
        String expectedOwner = request.getHeader("X-Cart-Owner");
        if (expectedOwner != null && !expectedOwner.equals(CartService.ownerKey(authentication))) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.CONFLICT, "Tài khoản đã thay đổi. Vui lòng tải lại giỏ hàng.");
        }
        cart.clear(request.getSession(false), authentication);
    }
}
