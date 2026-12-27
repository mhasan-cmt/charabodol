package com.plantswap.deal.dto;

import com.plantswap.common.Normalize;
import com.plantswap.deal.domain.DealEnums.HandoverMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/** Request bodies for the deal endpoints. Text is trimmed; blank optional text becomes null. */
public final class DealRequests {

    private DealRequests() {}

    /**
     * Type is inferred from the target. SWAP needs {@code offeredListingId}; GIVEAWAY/SELL must not send one.
     * A {@code deliveryAddress} asks for home delivery (the listing must offer it); none = pickup/meetup.
     */
    @Schema(name = "CreateDealRequest")
    public record Create(@NotNull UUID targetListingId, UUID offeredListingId, @Size(max = 500) String message,
            @Size(max = 300) String deliveryAddress) {
        public Create {
            message = Normalize.text(message);
            deliveryAddress = Normalize.text(deliveryAddress);
        }
    }

    @Schema(name = "DeclineDealRequest")
    public record Decline(@Size(max = 300) String reason) {
        public Decline {
            reason = Normalize.text(reason);
        }
    }

    @Schema(name = "CancelDealRequest")
    public record Cancel(@NotBlank @Size(max = 300) String reason) {
        public Cancel {
            reason = Normalize.text(reason);
        }
    }

    @Schema(name = "HandoverRequest")
    public record Handover(@NotNull HandoverMethod method, @NotBlank @Size(max = 200) String place,
            @NotNull @Future Instant at) {
        public Handover {
            place = Normalize.text(place);
        }
    }

    /** EC06. Reasons match the reports table. */
    @Schema(name = "ReportProblemRequest")
    public record ReportProblem(@NotNull @Pattern(regexp = "SPAM|SCAM|ABUSE|INAPPROPRIATE|OTHER") String reason,
            @Size(max = 1000) String details) {
        public ReportProblem {
            details = Normalize.text(details);
        }
    }
}
