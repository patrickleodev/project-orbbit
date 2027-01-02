package com.orbbit.room;

import java.util.List;

public record TableCallEvent(
        String kind,
        List<String> participantIds,
        List<CallParticipant> participants,
        String fromParticipantId,
        String toParticipantId,
        String descriptionType,
        String sdp,
        String candidate,
        String sdpMid,
        Integer sdpMLineIndex
) {
    public static TableCallEvent state(List<String> participantIds, List<CallParticipant> participants) {
        return new TableCallEvent("state", participantIds, participants, null, null, null, null, null, null, null);
    }

    public static TableCallEvent signal(
            String fromParticipantId,
            String toParticipantId,
            String descriptionType,
            String sdp,
            String candidate,
            String sdpMid,
            Integer sdpMLineIndex
    ) {
        return new TableCallEvent(
                "signal", null, null, fromParticipantId, toParticipantId, descriptionType, sdp,
                candidate, sdpMid, sdpMLineIndex
        );
    }

    public record CallParticipant(String participantId, String displayName, String color) {
    }
}
