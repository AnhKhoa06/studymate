package com.studymate.common.event;

// Phat khi thanh vien tu roi khoi nhom.
// Module group phat, Huy lang nghe de thong bao cho truong nhom.
public record MemberLeftEvent(
        Long groupId,
        String groupName,
        Long leftUserId
) {
}
