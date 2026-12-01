package com.ebike.model.entity.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** One cart per account. Only product/variant IDs, quantities and canonical slugs are stored. */
@Entity
@Table(name = "user_carts")
public class UserCart {
    @Id
    @Column(name = "user_id")
    private Long userId;

    @Lob
    @Column(name = "items_json", nullable = false, columnDefinition = "LONGTEXT")
    private String itemsJson = "[]";

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getItemsJson() { return itemsJson; }
    public void setItemsJson(String itemsJson) { this.itemsJson = itemsJson; }

    @PrePersist
    @PreUpdate
    void timestamp() { updatedAt = LocalDateTime.now(); }
}
