package com.pricepulse.pricepulse_backend.interfaces.rest;

import com.pricepulse.pricepulse_backend.application.dto.UserResponse;
import com.pricepulse.pricepulse_backend.application.dto.UserSessionRequest;
import com.pricepulse.pricepulse_backend.application.service.WatchlistService;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.User;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final WatchlistService watchlistService;

    public UserController(WatchlistService watchlistService) {
        this.watchlistService = watchlistService;
    }

    @PostMapping("/session")
    public ResponseEntity<UserResponse> createOrGetSession(@RequestBody UserSessionRequest request) {
        String email = request != null ? request.email() : null;
        User user = watchlistService.getOrCreateUser(email);
        return ResponseEntity.ok(new UserResponse(user.getId(), user.getEmail(), user.getCreatedAt()));
    }
}