package com.plantswap.common;

import java.util.List;

/** Pagination envelope (CLAUDE.md): {@code ?page=&size=} → {@code {items, page, size, total}}. */
public record PageResponse<T>(List<T> items, int page, int size, long total) {

    public static final int MAX_SIZE = 50;

    /** Clamps client-supplied paging so a request can't ask for an unbounded page. */
    public static int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_SIZE);
    }
}
