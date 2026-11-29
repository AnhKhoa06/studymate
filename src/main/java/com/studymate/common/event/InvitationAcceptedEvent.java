package com.studymate.common.event;

// Phat khi nguoi duoc moi chap nhan loi moi.
// Module group phat, Huy lang nghe de thong bao cho truong nhom.
public record InvitationAcceptedEvent(
        Long groupId,
        String groupName,
        Long newMemberUserId,
        String newMemberFullName
) {
}
