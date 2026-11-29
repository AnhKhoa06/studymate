package com.studymate.common.event;

// Phat khi truong nhom xoa mot thanh vien khoi nhom.
// Module group phat, Huy lang nghe de thong bao cho thanh vien bi xoa.
public record MemberRemovedEvent(
        Long groupId,
        String groupName,
        Long removedUserId,
        Long removedByUserId
) {
}
