package com.api.crud.services;

import com.api.crud.DTO.UserDetailAdminResponseDTO;
import com.api.crud.DTO.UserListAdminResponseDTO;
import com.api.crud.DTO.UserResponseDTO;
import com.api.crud.models.entity.UserModel;
import com.api.crud.repositories.UserDao;
import com.api.crud.validation.InputRules;

import org.modelmapper.ModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class AdminUserService {

    private static final Logger logger = LoggerFactory.getLogger(AdminUserService.class);

    private final UserDao userDao;
    private final ModelMapper modelMapper;

    public AdminUserService(
            UserDao userDao,
            ModelMapper modelMapper) {
        this.userDao = userDao;
        this.modelMapper = modelMapper;
    }

    public List<UserListAdminResponseDTO> getUserByName(String firstName, String lastName) {
        logger.info(
                "Starting to process search for users with name: {} and lastName: {}",
                firstName,
                lastName);
        List<UserModel> users = userDao.getUserByName(firstName, lastName);
        List<UserListAdminResponseDTO> response =
                users.stream()
                        .map(user -> modelMapper.map(user, UserListAdminResponseDTO.class))
                        .collect(Collectors.toList());
        if (response.isEmpty()) {
            logger.debug("No users found with name: {} and lastName: {}", firstName, lastName);
        }
        return response;
    }

    public Optional<UserDetailAdminResponseDTO> getUserByEmail(String email) {
        logger.info("Starting to process search for user with email: {}", email);
        Optional<UserDetailAdminResponseDTO> response =
                userDao.getUserByEmail(email)
                        .map(user -> modelMapper.map(user, UserDetailAdminResponseDTO.class));
        if (response.isEmpty()) {
            logger.debug("User with email {} not found", email);
        }
        return response;
    }

    public List<UserResponseDTO> getUsers() {
        logger.info("Starting to process getUsers in service");
        List<UserModel> users = userDao.getUsers();
        if (users.isEmpty()) {
            logger.debug("No users found in service.");
        }
        // Mapear lista de usuarios a DTOs
        List<UserResponseDTO> userResponseDTOS =
                users.stream()
                        .map(user -> modelMapper.map(user, UserResponseDTO.class))
                        .collect(Collectors.toList());
        logger.info("Successfully retrieved {} users", users.size());
        return userResponseDTOS;
    }

    public Page<UserListAdminResponseDTO> getUserAdmin(Pageable pageable, String role) {
        InputRules.page(pageable);
        logger.info(
                "Processing admin user listing - page: {}, size: {}, role: {}",
                pageable.getPageNumber(),
                pageable.getPageSize(),
                role);
        Page<UserModel> users = userDao.getUserAdmin(pageable, role);
        Page<UserListAdminResponseDTO> userResponseDTOs =
                users.map(user -> modelMapper.map(user, UserListAdminResponseDTO.class));
        logger.info("Successfully retrieved {} users", userResponseDTOs.getTotalElements());
        return userResponseDTOs;
    }

    public Optional<UserDetailAdminResponseDTO> getUserById(Long id) {
        logger.info("Starting to process search for user with ID: {}", id);
        Optional<UserDetailAdminResponseDTO> userAdminDetailResponseDTO =
                userDao.getUserById(id)
                        .map(user -> modelMapper.map(user, UserDetailAdminResponseDTO.class));
        if (userAdminDetailResponseDTO.isEmpty()) {
            logger.debug("User with ID {} not found", id);
        }
        return userAdminDetailResponseDTO;
    }
}
