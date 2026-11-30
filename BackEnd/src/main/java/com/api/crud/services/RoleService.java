package com.api.crud.services;

import com.api.crud.DTO.RoleDTO;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.Role;
import com.api.crud.repositories.RoleDao;

import org.modelmapper.ModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class RoleService {

    private static final Logger logger = LoggerFactory.getLogger(RoleService.class);

    @Autowired
    private RoleDao roleDao;

    @Autowired
    private ModelMapper modelMapper;

    public Optional<RoleDTO> getRoleByName(String roleName) {
        Optional<RoleDTO> roleDTO =
                roleDao.getRoleByName(roleName).map(role -> modelMapper.map(role, RoleDTO.class));
        if (roleDTO.isPresent()) {
            logger.debug("Role {} found in RoleService.", roleName);
        } else {
            logger.debug("Role {} not found in RoleService.", roleName);
        }
        return roleDTO;
    }

    public Optional<RoleDTO> getRoleById(Long id) {
        logger.info("Starting to process getRoleBy id with id {} in services", id);
        Optional<RoleDTO> roleDTO =
                roleDao.getRoleById(id).map(role -> modelMapper.map(role, RoleDTO.class));
        if (roleDTO.isPresent()) {
            logger.debug("Role with id {} was found in services", id);
        } else {
            logger.debug("Role with id {} wasn't found in services", id);
        }
        return roleDTO;
    }

    public List<RoleDTO> getRoles() {
        logger.debug("Retrieving all roles from RoleService...");
        List<RoleDTO> roleDTOs =
                roleDao.getRoles().stream()
                        .map(role -> modelMapper.map(role, RoleDTO.class))
                        .collect(Collectors.toList());
        logger.debug("Successfully retrieved {} roles from RoleService.", roleDTOs.size());
        return roleDTOs;
    }

    public void saveRole(RoleDTO roleDTO) {
        throw new BusinessConflictException(
                "El catalogo de roles es fijo; los roles se asignan desde la administracion de usuarios");
    }

    public boolean deleteRoleById(Long id) {
        if (roleDao.getRoleById(id).isEmpty()) return false;
        throw new BusinessConflictException("Los roles fijos del sistema no se pueden eliminar");
    }
}
