package com.api.crud.services;

import com.api.crud.DTO.LoginRequestDTO;
import com.api.crud.DTO.UserRegisterDTO;
import com.api.crud.config.JWTUtil;
import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.exceptions.ForbiddenOperationException;
import com.api.crud.exceptions.UnauthenticatedException;
import com.api.crud.models.entity.Role;
import com.api.crud.models.entity.UserModel;
import com.api.crud.models.enums.AccountStatus;
import com.api.crud.repositories.RoleDao;
import com.api.crud.repositories.UserDao;

import org.modelmapper.ModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;

@Service
public class UserAuthenticationService {

    private static final Logger logger = LoggerFactory.getLogger(UserAuthenticationService.class);

    private final UserDao userDao;
    private final RoleDao roleDao;
    private final JWTUtil jwtUtil;
    private final ModelMapper modelMapper;
    private final PasswordEncoder passwordEncoder;
    private final EmailVerificationService emailVerificationService;

    public UserAuthenticationService(
            UserDao userDao,
            RoleDao roleDao,
            JWTUtil jwtUtil,
            ModelMapper modelMapper,
            PasswordEncoder passwordEncoder,
            EmailVerificationService emailVerificationService) {
        this.userDao = userDao;
        this.roleDao = roleDao;
        this.jwtUtil = jwtUtil;
        this.modelMapper = modelMapper;
        this.passwordEncoder = passwordEncoder;
        this.emailVerificationService = emailVerificationService;
    }

    public String login(LoginRequestDTO loginRequestDTO) {
        UserModel user =
                userDao.getUserByEmail(loginRequestDTO.getEmail())
                        .orElseThrow(
                                () ->
                                        new UnauthenticatedException(
                                                "Email o contraseña incorrectos"));
        if (!passwordEncoder.matches(loginRequestDTO.getPassword(), user.getPassword())) {
            throw new UnauthenticatedException("Email o contraseña incorrectos");
        }
        if (user.getStatus() == AccountStatus.PENDING_VERIFICATION) {
            throw new ForbiddenOperationException(
                    "Debe verificar su correo antes de iniciar sesion");
        }
        if (user.getStatus() != AccountStatus.ACTIVE || !user.isEmailVerified()) {
            throw new ForbiddenOperationException("La cuenta no esta activa");
        }
        return jwtUtil.generateToken(
                user.getEmail(), user.getRoleNames().stream().toList(), user.getAuthVersion());
    }

    @Transactional
    public void register(UserRegisterDTO userRegisterDTO) {
        if (userDao.getUserByEmail(userRegisterDTO.getEmail()).isPresent()) {
            throw new BusinessConflictException("Ya existe una cuenta con ese email");
        }
        logger.info("Starting to process register users in service");
        UserModel userModel = modelMapper.map(userRegisterDTO, UserModel.class);
        userModel.setPassword(passwordEncoder.encode(userModel.getPassword()));
        if (userModel.getRoles() == null) {
            userModel.setRoles(new HashSet<>());
        }
        Role role =
                roleDao.getRoleByName("CLIENT")
                        .orElseThrow(
                                () -> {
                                    logger.debug("Registration failed: Role CLIENT does not exist");
                                    return new IllegalStateException(
                                            "El rol CLIENT no existe en la base de datos");
                                });
        userModel.getRoles().add(role);
        userModel.setStatus(AccountStatus.PENDING_VERIFICATION);
        userModel.setEmailVerified(false);
        if (userModel.getOrders() == null) {
            userModel.setOrders(new ArrayList<>());
        }
        userDao.register(userModel);
        logger.info("User {} registered successfully", userRegisterDTO.getEmail());
        emailVerificationService.prepareRegistration(userModel);
    }
}
