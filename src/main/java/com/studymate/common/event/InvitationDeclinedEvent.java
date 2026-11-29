package com.studymate.common.event;

// Phat khi nguoi duoc moi tu choi loi moi.
// Module group phat, Huy lang nghe de thong bao cho truong nhom.
public record InvitationDeclinedEvent(
        Long groupId,
        String groupName,
        Long declinedByUserId
) {
}
