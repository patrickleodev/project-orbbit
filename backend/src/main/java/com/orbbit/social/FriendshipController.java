package com.orbbit.social;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/friends")
public class FriendshipController {
    private final FriendshipService friendshipService;

    public FriendshipController(FriendshipService friendshipService) {
        this.friendshipService = friendshipService;
    }

    @GetMapping
    public FriendOverview getOverview(Principal principal) {
        return friendshipService.getOverview(principal.getName());
    }

    @GetMapping("/with/{username}")
    public FriendshipState getState(@PathVariable String username, Principal principal) {
        return friendshipService.getState(principal.getName(), username);
    }

    @PostMapping("/{username}/requests")
    public org.springframework.http.ResponseEntity<FriendshipState> sendRequest(
            @PathVariable String username,
            Principal principal
    ) {
        return org.springframework.http.ResponseEntity.status(HttpStatus.CREATED)
                .body(friendshipService.sendRequest(principal.getName(), username));
    }

    @PostMapping("/{username}/accept")
    public FriendshipState acceptRequest(@PathVariable String username, Principal principal) {
        return friendshipService.acceptRequest(principal.getName(), username);
    }

    @PostMapping("/{username}/decline")
    public FriendshipState declineRequest(@PathVariable String username, Principal principal) {
        return friendshipService.declineRequest(principal.getName(), username);
    }

    @DeleteMapping("/{username}")
    public FriendshipState removeFriend(@PathVariable String username, Principal principal) {
        return friendshipService.removeFriend(principal.getName(), username);
    }
}
