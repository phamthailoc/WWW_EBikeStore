package com.ebike.repository.order;

import com.ebike.model.entity.order.OrderBulkVerification;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderBulkVerificationRepository extends JpaRepository<OrderBulkVerification, Long> {
}
