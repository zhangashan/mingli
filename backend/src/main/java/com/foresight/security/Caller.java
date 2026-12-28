package com.foresight.security;

import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;

public record Caller(Long userId, Long guestId) {
    public static final Caller ANONYMOUS = new Caller(null, null);
    public boolean isUser() { return userId != null; }
    public boolean isGuest() { return guestId != null; }
    public boolean isAnonymous() { return userId == null && guestId == null; }
    public Long requireUser() { if (userId == null) throw new ApiException(ErrorCode.UNAUTHORIZED); return userId; }
    public Caller requireOwner() { if (isAnonymous()) throw new ApiException(ErrorCode.UNAUTHORIZED); return this; }
    public void checkOwner(Long ownerUser, Long ownerGuest) {
        boolean ok = isUser() ? userId.equals(ownerUser) : isGuest() && guestId.equals(ownerGuest);
        if (!ok) throw new ApiException(ErrorCode.FORBIDDEN);
    }
}
