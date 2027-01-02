package com.orbbit.social;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/messages")
public class PrivateMessageController {
    private final PrivateMessageService privateMessageService;

    public PrivateMessageController(PrivateMessageService privateMessageService) {
        this.privateMessageService = privateMessageService;
    }

    @GetMapping("/{username}")
    public List<PrivateMessage> getRecentMessages(@PathVariable String username, Principal principal) {
        return privateMessageService.getRecentMessages(principal.getName(), username);
    }

    @PostMapping("/{username}")
    public ResponseEntity<PrivateMessage> sendMessage(
            @PathVariable String username,
            @Valid @RequestBody MessageRequest request,
            Principal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(privateMessageService.sendMessage(principal.getName(), username, request.content()));
    }

    public record MessageRequest(@NotBlank @Size(max = 500) String content) {
    }
}
