package tn.souktn.dispute.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/disputes/{id}/vendor-response. */
public record VendorResponseRequest(
        @NotNull(message = "vendorId est obligatoire") Long vendorId,
        @NotBlank(message = "message est obligatoire")
        @Size(max = 2000, message = "message : 2000 caractères maximum") String message) {
}
