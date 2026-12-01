package com.ebike.controller.order;

import com.ebike.service.order.BulkOrderReviewService;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/manager/orders/bulk-reviews")
public class BulkOrderReviewController {
    private final BulkOrderReviewService reviews;
    public BulkOrderReviewController(BulkOrderReviewService reviews) { this.reviews = reviews; }
    @GetMapping
    @PreAuthorize("hasAuthority('order:view-all')")
    public Map<Long, BulkOrderReviewService.Review> list() { return reviews.currentReviews(); }
    @PatchMapping("/{orderId}/verify")
    @PreAuthorize("hasAuthority('order:view-all') and hasAuthority('order:update-status')")
    public BulkOrderReviewService.Review verify(@PathVariable Long orderId, Authentication authentication) {
        return reviews.verify(orderId, authentication.getName());
    }
}
