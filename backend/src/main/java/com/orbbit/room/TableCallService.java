package com.orbbit.room;

import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TableCallService {
    private static final int MAX_SDP_LENGTH = 100_000;
    private static final int MAX_CANDIDATE_LENGTH = 4_000;

    private final RoomAvatarRepository avatarRepository;
    private final TopicTableRepository tableRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final Map<CallKey, LinkedHashMap<String, TableCallEvent.CallParticipant>> participants = new HashMap<>();

    public TableCallService(RoomAvatarRepository avatarRepository,
                            TopicTableRepository tableRepository,
                            SimpMessagingTemplate messagingTemplate) {
        this.avatarRepository = avatarRepository;
        this.tableRepository = tableRepository;
        this.messagingTemplate = messagingTemplate;
    }

    public synchronized void join(String sessionId, String roomId, String tableId, String participantId) {
        requireSeated(sessionId, roomId, tableId);
        validateParticipantId(participantId);
        RoomAvatarEntity avatar = avatarRepository.findBySessionIdAndRoomId(sessionId, roomId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Sit at this table before joining its call."));
        CallKey key = new CallKey(roomId, tableId);
        LinkedHashMap<String, TableCallEvent.CallParticipant> tableParticipants =
                participants.computeIfAbsent(key, unused -> new LinkedHashMap<>());
        boolean alreadyUsed = tableParticipants.entrySet().stream()
                .anyMatch(entry -> entry.getValue().participantId().equals(participantId)
                        && !entry.getKey().equals(sessionId));
        if (alreadyUsed) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That call participant is already connected.");
        }
        tableParticipants.put(sessionId, new TableCallEvent.CallParticipant(
                participantId, avatar.getDisplayName(), avatar.getColor()));
        publishState(key, tableParticipants);
    }

    public synchronized void leave(String sessionId, String roomId, String tableId) {
        leaveFromTable(sessionId, new CallKey(roomId, tableId));
    }

    public synchronized void publishCurrentState(String sessionId,
                                                String roomId,
                                                String tableId,
                                                String requestId) {
        requireRoomMember(sessionId, roomId, tableId);
        validateParticipantId(requestId);
        CallKey key = new CallKey(roomId, tableId);
        LinkedHashMap<String, TableCallEvent.CallParticipant> tableParticipants = participants.get(key);
        messagingTemplate.convertAndSend(
                stateDestination(key, requestId),
                stateEvent(tableParticipants == null ? new LinkedHashMap<>() : tableParticipants)
        );
    }

    public synchronized void leaveAll(String sessionId) {
        List<CallKey> affectedTables = participants.entrySet().stream()
                .filter(entry -> entry.getValue().containsKey(sessionId))
                .map(Map.Entry::getKey)
                .toList();
        affectedTables.forEach(key -> leaveFromTable(sessionId, key));
    }

    public synchronized void signal(String sessionId, String roomId, String tableId, CallSignalCommand command) {
        requireSeated(sessionId, roomId, tableId);
        CallKey key = new CallKey(roomId, tableId);
        LinkedHashMap<String, TableCallEvent.CallParticipant> tableParticipants = participants.get(key);
        TableCallEvent.CallParticipant sender = tableParticipants == null ? null : tableParticipants.get(sessionId);
        String senderId = sender == null ? null : sender.participantId();
        if (senderId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Join the table call before sending a signal.");
        }
        validateSignal(command);
        boolean targetExists = tableParticipants.values().stream()
                .anyMatch(participant -> participant.participantId().equals(command.targetParticipantId()));
        if (!targetExists || senderId.equals(command.targetParticipantId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Call participant not found.");
        }
        messagingTemplate.convertAndSend(
                signalDestination(key, command.targetParticipantId()),
                TableCallEvent.signal(
                        senderId,
                        command.targetParticipantId(),
                        command.descriptionType(),
                        command.sdp(),
                        command.candidate(),
                        command.sdpMid(),
                        command.sdpMLineIndex()
                )
        );
    }

    public synchronized boolean isParticipant(String sessionId, String roomId, String tableId,
                                              String participantId) {
        LinkedHashMap<String, TableCallEvent.CallParticipant> tableParticipants =
                participants.get(new CallKey(roomId, tableId));
        return tableParticipants != null && tableParticipants.containsKey(sessionId)
                && participantId.equals(tableParticipants.get(sessionId).participantId());
    }

    private void leaveFromTable(String sessionId, CallKey key) {
        LinkedHashMap<String, TableCallEvent.CallParticipant> tableParticipants = participants.get(key);
        if (tableParticipants == null || tableParticipants.remove(sessionId) == null) {
            return;
        }
        publishState(key, tableParticipants);
        if (tableParticipants.isEmpty()) {
            participants.remove(key);
        }
    }

    private void publishState(CallKey key,
                              LinkedHashMap<String, TableCallEvent.CallParticipant> tableParticipants) {
        messagingTemplate.convertAndSend(destination(key), stateEvent(tableParticipants));
    }

    private TableCallEvent stateEvent(
            LinkedHashMap<String, TableCallEvent.CallParticipant> tableParticipants) {
        List<String> participantIds = new ArrayList<>(tableParticipants.values().stream()
                .map(TableCallEvent.CallParticipant::participantId)
                .toList());
        participantIds.sort(String::compareTo);
        List<TableCallEvent.CallParticipant> callParticipants = tableParticipants.values().stream()
                .sorted((first, second) -> first.participantId().compareTo(second.participantId()))
                .toList();
        return TableCallEvent.state(participantIds, callParticipants);
    }

    private String destination(CallKey key) {
        return "/topic/rooms/" + key.roomId() + "/tables/" + key.tableId() + "/calls";
    }

    private String signalDestination(CallKey key, String participantId) {
        return destination(key) + "/" + participantId;
    }

    private String stateDestination(CallKey key, String requestId) {
        return destination(key) + "/state/" + requestId;
    }

    private void requireSeated(String sessionId, String roomId, String tableId) {
        if (tableRepository.findByIdAndRoomId(tableId, roomId).isEmpty()
                || avatarRepository.findBySessionIdAndRoomId(sessionId, roomId)
                .filter(avatar -> tableId.equals(avatar.getSeatedTableId()))
                .isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sit at this table before joining its call.");
        }
    }

    private void requireRoomMember(String sessionId, String roomId, String tableId) {
        if (sessionId == null
                || tableRepository.findByIdAndRoomId(tableId, roomId).isEmpty()
                || avatarRepository.findBySessionIdAndRoomId(sessionId, roomId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Enter this room to view its call roster.");
        }
    }

    private void validateParticipantId(String participantId) {
        try {
            UUID.fromString(participantId);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid call participant ID is required.");
        }
    }

    private void validateSignal(CallSignalCommand command) {
        if (command == null || command.targetParticipantId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A call signal and target are required.");
        }
        validateParticipantId(command.targetParticipantId());
        if ("description".equals(command.kind())) {
            if (!("offer".equals(command.descriptionType()) || "answer".equals(command.descriptionType()))
                    || command.sdp() == null || command.sdp().isBlank()
                    || command.sdp().length() > MAX_SDP_LENGTH) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid WebRTC session description.");
            }
        } else if ("candidate".equals(command.kind())) {
            if (command.candidate() == null || command.candidate().isBlank()
                    || command.candidate().length() > MAX_CANDIDATE_LENGTH
                    || (command.sdpMid() != null && command.sdpMid().length() > 256)
                    || (command.sdpMLineIndex() != null && command.sdpMLineIndex() < 0)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid WebRTC ICE candidate.");
            }
        } else if ("renegotiate".equals(command.kind())) {
            if (!"renegotiate".equals(command.descriptionType())
                    || command.sdp() != null
                    || command.candidate() != null
                    || command.sdpMid() != null
                    || command.sdpMLineIndex() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid call renegotiation request.");
            }
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown call signal.");
        }
    }

    private record CallKey(String roomId, String tableId) {
    }

    public record CallJoinCommand(String participantId) {
    }

    public record CallStateCommand(String requestId) {
    }

    public record CallSignalCommand(
            String kind,
            String targetParticipantId,
            String descriptionType,
            String sdp,
            String candidate,
            String sdpMid,
            Integer sdpMLineIndex
    ) {
    }
}
