package com.example.backend.model.enums;

public enum AdminMemberStatus {
    ACTIVE,
    SUSPENDED,
    DELETED;

    public static AdminMemberStatus of(MemberStatus status, boolean suspended) {
        if (status == MemberStatus.DELETED) return DELETED;
        return suspended ? SUSPENDED : ACTIVE;
    }
}
