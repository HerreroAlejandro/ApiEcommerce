package com.api.crud.services;

import com.api.crud.DTO.PasswordChangeRequestDTO;
import com.api.crud.DTO.PasswordResetDTO;
import com.api.crud.exceptions.ExternalServiceException;
import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.models.entity.PasswordResetToken;
import com.api.crud.models.entity.UserModel;
import com.api.crud.repositories.AccountRecoveryTokenDao;
import com.api.crud.repositories.PasswordResetTokenDao;
import com.api.crud.repositories.UserDao;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserPasswordService {

    private static final Logger logger = LoggerFactory.getLogger(UserPasswordService.class);

    private final UserDao userDao;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final PasswordResetTokenDao passwordResetTokenDao;
    private final AccountRecoveryTokenDao accountRecoveryTokenDao;

    public UserPasswordService(
            UserDao userDao,
            PasswordEncoder passwordEncoder,
            EmailService emailService,
            PasswordResetTokenDao passwordResetTokenDao,
            AccountRecoveryTokenDao accountRecoveryTokenDao) {
        this.userDao = userDao;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.passwordResetTokenDao = passwordResetTokenDao;
        this.accountRecoveryTokenDao = accountRecoveryTokenDao;
    }

    @Transactional
    public void changePassword(String email, PasswordChangeRequestDTO dto) {
        UserModel user =
                userDao.getUserByEmail(email)
                        .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        if (!passwordEncoder.matches(dto.getCurrentPassword(), user.getPassword())) {
            throw new InvalidRequestException("Contraseña actual incorrecta");
        }
        if (!dto.getNewPassword().equals(dto.getConfirmPassword())) {
            throw new InvalidRequestException("La nueva contraseña y su confirmación no coinciden");
        }
        updatePasswordAndInvalidateTokens(user, dto.getNewPassword());
    }

    @Transactional
    public void resetPasswordByAdmin(Long id, PasswordResetDTO dto) {
        UserModel user =
                userDao.getUserById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        if (!dto.getNewPassword().equals(dto.getConfirmPassword())) {
            throw new InvalidRequestException("La nueva contraseña y su confirmación no coinciden");
        }
        updatePasswordAndInvalidateTokens(user, dto.getNewPassword());
    }

    @Transactional
    public void requestPasswordReset(String email) {
        logger.info("Starting password reset request for email: {}", email);
        Optional<UserModel> optionalUser = userDao.getUserByEmail(email);
        if (optionalUser.isEmpty()) {
            logger.debug("No user found for password reset request");
            return;
        }
        UserModel user = optionalUser.get();
        passwordResetTokenDao.invalidateTokensByUser(user);
        String token = UUID.randomUUID().toString();
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setToken(token);
        resetToken.setUser(user);
        resetToken.setCreatedAt(LocalDateTime.now());
        resetToken.setExpirationDate(LocalDateTime.now().plusMinutes(30));
        resetToken.setUsed(false);
        passwordResetTokenDao.save(resetToken);
        String subject = "Password reset";
        String body = "Use the following token to reset your password: " + token;
        if (!emailService.sendEmail(email, subject, body)) {
            throw new ExternalServiceException("No se pudo enviar el correo de recuperacion");
        }
        logger.info("Password reset token generated successfully");
    }

    @Transactional
    public void resetPasswordByToken(String token, PasswordResetDTO dto) {
        PasswordResetToken resetToken =
                passwordResetTokenDao
                        .getByToken(token)
                        .orElseThrow(
                                () ->
                                        new InvalidRequestException(
                                                "Token de recuperación inválido"));
        if (resetToken.isUsed()) {
            throw new InvalidRequestException("El token de recuperación ya fue utilizado");
        }
        if (resetToken.getExpirationDate().isBefore(LocalDateTime.now())) {
            throw new InvalidRequestException("El token de recuperación ha expirado");
        }
        if (!dto.getNewPassword().equals(dto.getConfirmPassword())) {
            throw new InvalidRequestException("La nueva contraseña y su confirmación no coinciden");
        }
        UserModel user = resetToken.getUser();
        updatePasswordAndInvalidateTokens(user, dto.getNewPassword());
        resetToken.setUsed(true);
    }

    private void updatePasswordAndInvalidateTokens(UserModel user, String newPassword) {
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setAuthVersion(Math.incrementExact(user.getAuthVersion()));
        userDao.update(user);
        passwordResetTokenDao.invalidateTokensByUser(user);
        accountRecoveryTokenDao.invalidateTokensByUser(user);
    }
}
