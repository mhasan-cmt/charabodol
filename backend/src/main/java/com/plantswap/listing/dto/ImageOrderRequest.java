package com.plantswap.listing.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Every current image id exactly once; the first becomes the cover. */
public record ImageOrderRequest(@NotNull List<Long> imageIds) {}
