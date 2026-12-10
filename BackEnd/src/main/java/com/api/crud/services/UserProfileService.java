package com.api.crud.services;

import com.api.crud.DTO.UserResponseDTO;
import com.api.crud.DTO.UserUpdateRequestDTO;
import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.models.entity.UserModel;
import com.api.crud.repositories.UserDao;

import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class UserProfileService {

    private final UserDao users;
    private final ModelMapper mapper;

    public UserProfileService(UserDao users, ModelMapper mapper) {
        this.users = users;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public Optional<UserResponseDTO> getProfile(String email) {
        return users.getUserByEmail(email).map(user -> mapper.map(user, UserResponseDTO.class));
    }

    @Transactional
    public UserResponseDTO updateMyProfile(String email, UserUpdateRequestDTO changes) {
        UserModel user = users.getUserByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User with email " + email + " not found."));
        if (changes.getFirstName() != null) user.setFirstName(changes.getFirstName());
        if (changes.getLastName() != null) user.setLastName(changes.getLastName());
        if (changes.getPhone() != null) user.setPhone(changes.getPhone());
        users.update(user);
        return mapper.map(user, UserResponseDTO.class);
    }
}
