package com.orbbit.social;

import com.orbbit.account.UserProfileEntity;
import com.orbbit.account.UserProfileService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Service
public class PrivateMessageService {
    private final UserProfileService profileService;
    private final FriendshipRepository friendshipRepository;
    private final PrivateMessageRepository privateMessageRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public PrivateMessageService(UserProfileService profileService,
                                 FriendshipRepository friendshipRepository,
                                 PrivateMessageRepository privateMessageRepository,
                                 SimpMessagingTemplate messagingTemplate) {
        this.profileService = profileService;
        this.friendshipRepository = friendshipRepository;
        this.privateMessageRepository = privateMessageRepository;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional(readOnly = true)
    public List<PrivateMessage> getRecentMessages(String username, String otherUsername) {
        UserProfileEntity currentProfile = profileService.getAccount(username);
        UserProfileEntity otherProfile = profileService.getAccount(otherUsername);
        ensureFriends(currentProfile, otherProfile);
        List<PrivateMessageEntity> newestFirst = new ArrayList<>(
                privateMessageRepository.findRecentConversation(
                        currentProfile.getId(), otherProfile.getId(), PageRequest.of(0, 100)
                )
        );
        Collections.reverse(newestFirst);
        return newestFirst.stream().map(PrivateMessageEntity::toMessage).toList();
    }

    @Transactional
    public PrivateMessage sendMessage(String username, String recipientUsername, String content) {
        UserProfileEntity sender = profileService.getAccount(username);
        UserProfileEntity recipient = profileService.getAccount(recipientUsername);
        ensureFriends(sender, recipient);
        if (content == null || content.trim().isEmpty() || content.trim().length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Messages must contain 1-500 characters.");
        }

        PrivateMessage message = privateMessageRepository.saveAndFlush(
                new PrivateMessageEntity(sender, recipient, content.trim())
        ).toMessage();
        messagingTemplate.convertAndSendToUser(recipient.getUsername(), "/queue/private-messages", message);
        messagingTemplate.convertAndSendToUser(sender.getUsername(), "/queue/private-messages", message);
        return message;
    }

    private void ensureFriends(UserProfileEntity firstProfile, UserProfileEntity secondProfile) {
        if (firstProfile.getId().equals(secondProfile.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot message yourself.");
        }
        UUID firstId = firstProfile.getId();
        UUID secondId = secondProfile.getId();
        UUID lowId = firstId.compareTo(secondId) < 0 ? firstId : secondId;
        UUID highId = firstId.compareTo(secondId) < 0 ? secondId : firstId;
        FriendshipEntity relationship = friendshipRepository.findBetweenProfiles(lowId, highId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "You can only message an accepted friend."
                ));
        if (relationship.getStatus() != FriendshipEntity.Status.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only message an accepted friend.");
        }
    }
}
