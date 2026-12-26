package com.studymate.room.service;

// Giao dien mong kiem tra tu cach thanh vien nhom (tach phu thuoc sang module group)
public interface GroupMembershipChecker {

    boolean isGroupMember(Long userId, Long groupId);
}
