package com.orbbit.social;

import com.orbbit.account.PublicProfile;
import com.orbbit.account.UserProfileEntity;
import com.orbbit.account.UserProfileService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class FriendshipService {
    private final UserProfileService profileService;
    private final FriendshipRepository friendshipRepository;

    public FriendshipService(UserProfileService profileService, FriendshipRepository friendshipRepository) {
        this.profileService = profileService;
        this.friendshipRepository = friendshipRepository;
    }

    @Transactional(readOnly = true)
    public FriendOverview getOverview(String username) {
        UserProfileEntity currentProfile = profileService.getAccount(username);
        UUID currentId = currentProfile.getId();
        List<FriendshipEntity> relationships = friendshipRepository.findAllInvolving(currentId);
        List<PublicProfile> friends = relationships.stream()
                .filter(relationship -> relationship.getStatus() == FriendshipEntity.Status.ACCEPTED)
                .map(relationship -> PublicProfile.from(relationship.getOtherProfile(currentId)))
                .sorted(Comparator.comparing(PublicProfile::username))
                .toList();
        List<FriendOverview.FriendRequest> incoming = relationships.stream()
                .filter(relationship -> relationship.getStatus() == FriendshipEntity.Status.PENDING
                        && !relationship.getRequestedBy().getId().equals(currentId))
                .map(relationship -> new FriendOverview.FriendRequest(
                        PublicProfile.from(relationship.getRequestedBy()),
                        relationship.getCreatedAt()
                ))
                .sorted(Comparator.comparing(request -> request.profile().username()))
                .toList();
        List<FriendOverview.FriendRequest> outgoing = relationships.stream()
                .filter(relationship -> relationship.getStatus() == FriendshipEntity.Status.PENDING
                        && relationship.getRequestedBy().getId().equals(currentId))
                .map(relationship -> new FriendOverview.FriendRequest(
                        PublicProfile.from(relationship.getOtherProfile(currentId)),
                        relationship.getCreatedAt()
                ))
                .sorted(Comparator.comparing(request -> request.profile().username()))
                .toList();
        return new FriendOverview(friends, incoming, outgoing);
    }

    @Transactional(readOnly = true)
    public FriendshipState getState(String username, String targetUsername) {
        UserProfileEntity currentProfile = profileService.getAccount(username);
        UserProfileEntity targetProfile = profileService.getAccount(targetUsername);
        if (currentProfile.getId().equals(targetProfile.getId())) {
            return new FriendshipState("self");
        }
        return friendshipRepository.findBetweenProfiles(currentProfile.getId(), targetProfile.getId())
                .map(relationship -> stateFor(relationship, currentProfile.getId()))
                .orElseGet(() -> new FriendshipState("none"));
    }

    @Transactional
    public FriendshipState sendRequest(String username, String targetUsername) {
        UserProfileEntity currentProfile = profileService.getAccount(username);
        UserProfileEntity targetProfile = profileService.getAccount(targetUsername);
        ensureDifferentProfiles(currentProfile, targetProfile);
        if (findRelationship(currentProfile, targetProfile).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A friendship or request already exists.");
        }

        UserProfileEntity first = first(currentProfile, targetProfile);
        UserProfileEntity second = first == currentProfile ? targetProfile : currentProfile;
        try {
            friendshipRepository.saveAndFlush(new FriendshipEntity(first, second, currentProfile));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A friendship or request already exists.");
        }
        return new FriendshipState("outgoing");
    }

    @Transactional
    public FriendshipState acceptRequest(String username, String requesterUsername) {
        UserProfileEntity currentProfile = profileService.getAccount(username);
        UserProfileEntity requester = profileService.getAccount(requesterUsername);
        FriendshipEntity relationship = requireRelationship(currentProfile, requester);
        if (relationship.getStatus() != FriendshipEntity.Status.PENDING
                || relationship.getRequestedBy().getId().equals(currentProfile.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Incoming friend request not found.");
        }
        relationship.accept();
        return new FriendshipState("friends");
    }

    @Transactional
    public FriendshipState declineRequest(String username, String requesterUsername) {
        UserProfileEntity currentProfile = profileService.getAccount(username);
        UserProfileEntity requester = profileService.getAccount(requesterUsername);
        FriendshipEntity relationship = requireRelationship(currentProfile, requester);
        if (relationship.getStatus() != FriendshipEntity.Status.PENDING
                || relationship.getRequestedBy().getId().equals(currentProfile.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Incoming friend request not found.");
        }
        friendshipRepository.delete(relationship);
        return new FriendshipState("none");
    }

    @Transactional
    public FriendshipState removeFriend(String username, String friendUsername) {
        UserProfileEntity currentProfile = profileService.getAccount(username);
        UserProfileEntity friend = profileService.getAccount(friendUsername);
        FriendshipEntity relationship = requireRelationship(currentProfile, friend);
        if (relationship.getStatus() != FriendshipEntity.Status.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Friendship not found.");
        }
        friendshipRepository.delete(relationship);
        return new FriendshipState("none");
    }

    private FriendshipState stateFor(FriendshipEntity relationship, UUID currentId) {
        if (relationship.getStatus() == FriendshipEntity.Status.ACCEPTED) {
            return new FriendshipState("friends");
        }
        return new FriendshipState(relationship.getRequestedBy().getId().equals(currentId) ? "outgoing" : "incoming");
    }

    private java.util.Optional<FriendshipEntity> findRelationship(
            UserProfileEntity firstProfile,
            UserProfileEntity secondProfile
    ) {
        return friendshipRepository.findBetweenProfiles(firstProfile.getId(), secondProfile.getId());
    }

    private FriendshipEntity requireRelationship(UserProfileEntity firstProfile, UserProfileEntity secondProfile) {
        ensureDifferentProfiles(firstProfile, secondProfile);
        return findRelationship(firstProfile, secondProfile)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Friend request not found."));
    }

    private void ensureDifferentProfiles(UserProfileEntity firstProfile, UserProfileEntity secondProfile) {
        if (firstProfile.getId().equals(secondProfile.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot send a friend request to yourself.");
        }
    }

    private UserProfileEntity first(UserProfileEntity firstProfile, UserProfileEntity secondProfile) {
        return firstProfile.getId().compareTo(secondProfile.getId()) < 0 ? firstProfile : secondProfile;
    }
}
