package com.api.crud.controllers;

import com.api.crud.DTO.*;
import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.services.AccountStatusService;
import com.api.crud.services.EmailVerificationService;
import com.api.crud.services.UserAuthenticationService;
import com.api.crud.services.UserPasswordService;
import com.api.crud.services.UserProfileService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@RestController
@RequestMapping("/users")
public class UserController {

    private static final Logger logger = LoggerFactory.getLogger(UserController.class);

    @Autowired
    private UserAuthenticationService authenticationService;

    @Autowired
    private EmailVerificationService emailVerificationService;

    @Autowired
    private UserProfileService profileService;

    @Autowired
    private UserPasswordService passwordService;

    @Autowired
    private AccountStatusService accountStatusService;

    @PostMapping(path = "/register")
    public ResponseEntity<String> register(@Valid @RequestBody UserRegisterDTO userRegisterDTO) {
        authenticationService.register(userRegisterDTO);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body("Cuenta pendiente de verificacion. Revise su correo o solicite un reenvio.");
    }

    @PostMapping("/email-verification/resend")
    public ResponseEntity<String> resendEmailVerification(
            @Valid @RequestBody AccountRecoveryRequestDTO dto) {
        emailVerificationService.resend(dto.getEmail());
        return ResponseEntity.ok(
                "Si la cuenta permite la verificacion, recibira instrucciones por correo.");
    }

    @PostMapping("/email-verification/confirm")
    public ResponseEntity<String> confirmEmail(
            @Valid @RequestBody EmailVerificationRequestDTO dto) {
        emailVerificationService.confirm(dto.getToken());
        return ResponseEntity.ok("Correo verificado. Ya puede iniciar sesion.");
    }

    @PostMapping(path = "/login")
    public ResponseEntity<String> login(@Valid @RequestBody LoginRequestDTO loginRequestDTO) {
        return ResponseEntity.ok(authenticationService.login(loginRequestDTO));
    }

    @GetMapping("/profile")
    public ResponseEntity<UserResponseDTO> getProfile(Authentication authentication) {
        String email = authentication.getName();
        Optional<UserResponseDTO> user = profileService.getProfile(email);
        if (user.isPresent()) {
            return ResponseEntity.ok(user.get());
        }
        throw new ResourceNotFoundException();
    }

    @PatchMapping("/updateMyProfile")
    public ResponseEntity<UserResponseDTO> updateMyProfile(
            Authentication authentication, @Valid @RequestBody UserUpdateRequestDTO dto) {
        return ResponseEntity.ok(profileService.updateMyProfile(authentication.getName(), dto));
    }

    @PatchMapping("/changePassword")
    public ResponseEntity<String> changePassword(
            Authentication authentication, @Valid @RequestBody PasswordChangeRequestDTO dto) {
        String email = authentication.getName();
        logger.info("Received request to change password for authenticated user");
        passwordService.changePassword(email, dto);
        logger.info("Password changed successfully for authenticated user");
        return ResponseEntity.ok("Password updated successfully");
    }

    @PatchMapping("/deactivate")
    public ResponseEntity<String> deactivateMyAccount(Authentication authentication) {
        logger.info("Received request to deactivate authenticated user");
        accountStatusService.deactivateMyAccount(authentication.getName());
        logger.info("Authenticated user deactivated successfully");
        return ResponseEntity.ok("Account deactivated successfully");
    }

    @PostMapping("/account-recovery")
    public ResponseEntity<String> requestAccountRecovery(
            @Valid @RequestBody AccountRecoveryRequestDTO dto) {
        logger.info("Received account recovery request");
        accountStatusService.requestRecovery(dto.getEmail());
        return ResponseEntity.ok(
                "If an account exists with this email, recovery instructions have been sent.");
    }

    @PatchMapping("/account-recovery/activate")
    public ResponseEntity<String> activateAccountWithRecoveryToken(
            @RequestParam @NotBlank @Size(max = 128) String token) {
        logger.info("Received account activation request with recovery token");
        accountStatusService.activateWithRecoveryToken(token);
        logger.info("Account activated successfully with recovery token");
        return ResponseEntity.ok("Account activated successfully");
    }

    @PostMapping("/password-recovery")
    public ResponseEntity<String> requestPasswordReset(
            @Valid @RequestBody AccountRecoveryRequestDTO dto) {
        logger.info("Received password reset request");
        passwordService.requestPasswordReset(dto.getEmail());
        return ResponseEntity.ok(
                "If an account exists with this email, password reset instructions have been"
                    + " sent.");
    }

    @PatchMapping("/password-recovery/reset")
    public ResponseEntity<String> resetPasswordByToken(
            @RequestParam @NotBlank @Size(max = 128) String token,
            @Valid @RequestBody PasswordResetDTO dto) {
        logger.info("Received password reset request using recovery token");
        passwordService.resetPasswordByToken(token, dto);
        logger.info("Password reset successfully using recovery token");
        return ResponseEntity.ok("Password reset successfully");
    }
}
