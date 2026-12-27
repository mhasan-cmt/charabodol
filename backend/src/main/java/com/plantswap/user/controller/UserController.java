package com.plantswap.user.controller;

import com.plantswap.user.dto.PublicProfileResponse;
import com.plantswap.user.service.UserService;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping("/{publicId}")
    public PublicProfileResponse profile(@PathVariable UUID publicId) {
        return users.publicProfile(publicId);
    }
}
