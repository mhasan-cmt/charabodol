package com.plantswap.moderation;

import io.swagger.v3.oas.annotations.Parameter;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class BlockController {

    private final BlockService blocks;

    public BlockController(BlockService blocks) {
        this.blocks = blocks;
    }

    @PostMapping("/users/{publicId}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void block(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID publicId) {
        blocks.block(UUID.fromString(jwt.getSubject()), publicId);
    }

    @DeleteMapping("/users/{publicId}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID publicId) {
        blocks.unblock(UUID.fromString(jwt.getSubject()), publicId);
    }

    @GetMapping("/me/blocks")
    public List<BlockService.BlockedUser> mine(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return blocks.mine(UUID.fromString(jwt.getSubject()));
    }
}
