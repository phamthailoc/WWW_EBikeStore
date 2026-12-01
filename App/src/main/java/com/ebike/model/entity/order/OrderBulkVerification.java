package com.ebike.model.entity.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** Records staff verification of the exact set of purchases contributing to an order's current warning. */
@Entity
@Table(name = "order_bulk_verifications")
public class OrderBulkVerification {
    @Id @Column(name = "order_id")
    private Long orderId;
    @Column(name = "batch_key", nullable = false, length = 64)
    private String batchKey;
    @Column(name = "verified_by", nullable = false, length = 100)
    private String verifiedBy;
    @Column(name = "verified_at", nullable = false)
    private LocalDateTime verifiedAt;
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long value) { orderId = value; }
    public String getBatchKey() { return batchKey; }
    public void setBatchKey(String value) { batchKey = value; }
    public String getVerifiedBy() { return verifiedBy; }
    public void setVerifiedBy(String value) { verifiedBy = value; }
    public LocalDateTime getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(LocalDateTime value) { verifiedAt = value; }
}
