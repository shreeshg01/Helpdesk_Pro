package com.helpdeskpro.domain;

public enum Role {
    /** Raises tickets and follows their own tickets only. */
    USER,
    /** Works tickets: sees the whole queue, assigns, changes status and priority. */
    AGENT,
    /** Everything an agent can do, plus managing users' roles. */
    ADMIN;

    public boolean isStaff() {
        return this == AGENT || this == ADMIN;
    }
}
