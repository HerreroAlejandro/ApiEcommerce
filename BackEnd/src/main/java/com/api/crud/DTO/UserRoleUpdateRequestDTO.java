package com.api.crud.DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

import java.util.Set;

@Getter
@Setter
public class UserRoleUpdateRequestDTO {

    @NotEmpty
    @Size(max = 4)
    private Set<
                    @NotBlank
                    @Pattern(regexp = "ADMIN|SUPPORT|CLIENT|SELLER")
                    String>
            roles;

    @NotBlank
    @Size(max = 500)
    private String reason;
}
