package com.ebike.repository.user;

import com.ebike.model.entity.user.UserCart;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserCartRepository extends JpaRepository<UserCart, Long> {
}
