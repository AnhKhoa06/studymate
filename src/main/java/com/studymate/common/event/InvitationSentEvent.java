package com.studymate.common.event;

// Phat khi truong nhom gui loi moi tham gia nhom cho mot nguoi dung khac.
// Module group phat, Huy lang nghe de tao thong bao.
public record InvitationSentEvent(
        Long groupId,
        String groupName,
        Long invitedUserId,
        Long invitedByUserId
) {
}
