package com.orbbit.social;

import com.orbbit.account.PublicProfile;

import java.time.Instant;
import java.util.List;

public record FriendOverview(
        List<PublicProfile> friends,
        List<FriendRequest> incomingRequests,
        List<FriendRequest> outgoingRequests
) {
    public record FriendRequest(PublicProfile profile, Instant createdAt) {
    }
}
