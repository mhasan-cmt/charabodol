package com.plantswap.deal.domain;

import java.util.EnumSet;
import java.util.Set;

/** Values match the CHECK constraints in V5__deals.sql. Deal type reuses the listing type (SWAP/GIVEAWAY). */
public final class DealEnums {

    private DealEnums() {}

    public enum Status {
        PROPOSED, ACCEPTED, SCHEDULED, COMPLETED, DECLINED, WITHDRAWN, EXPIRED, CANCELLED;

        public static final Set<Status> OPEN = EnumSet.of(PROPOSED, ACCEPTED, SCHEDULED);
    }

    public enum HandoverMethod { MEETUP, PICKUP, DROPOFF }

    /** Who is acting. Participants are resolved per deal; SYSTEM = jobs and side effects. */
    public enum Actor { OWNER, REQUESTER, SYSTEM }

    /** What the viewer may do next — computed server-side so the UI never re-implements §2. */
    public enum Action {
        ACCEPT, DECLINE, WITHDRAW, CANCEL, PROPOSE_HANDOVER, CONFIRM_HANDOVER, CONFIRM_RECEIVED, REPORT_PROBLEM
    }
}
