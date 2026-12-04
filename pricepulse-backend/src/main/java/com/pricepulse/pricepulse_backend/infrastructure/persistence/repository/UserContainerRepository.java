package com.pricepulse.pricepulse_backend.infrastructure.persistence.repository;

import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.UserContainer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserContainerRepository extends JpaRepository<UserContainer,Long> {

    List<UserContainer> findByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<UserContainer> findByIdAndUserId(Long id, Long userId);
    
}