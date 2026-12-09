package com.api.crud.config;

import com.api.crud.models.entity.Role;
import com.api.crud.models.entity.UserModel;
import com.api.crud.models.enums.AccountStatus;
import com.api.crud.repositories.RoleDao;
import com.api.crud.repositories.UserDao;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

@Configuration
public class AdminInitializer {

    @Autowired
    private UserDao userDao;

    @Autowired
    private RoleDao roleDao;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${ADMIN_EMAIL}")
    private String adminEmail;

    @Value("${ADMIN_PASSWORD}")
    private String adminPassword;

    @Value("${ADMIN_FIRST_NAME:Admin}")
    private String adminFirstName;

    @Value("${ADMIN_LAST_NAME:Tienda}")
    private String adminLastName;

    @Bean
    @Order(2)
    CommandLineRunner createAdmin() {
        return args -> {
            Optional<UserModel> existingAdmin = userDao.getUserByEmail(adminEmail);
            if (existingAdmin.isPresent()) {
                System.out.println("El usuario ADMIN ya existe: " + adminEmail);
                return;
            }
            Role adminRole =
                    roleDao.getRoleByName("ADMIN")
                            .orElseThrow(
                                    () ->
                                            new RuntimeException(
                                                    "El rol ADMIN no existe en la base de datos"));
            UserModel admin = new UserModel();
            admin.setFirstName(adminFirstName);
            admin.setLastName(adminLastName);
            admin.setEmail(adminEmail);
            admin.setPhone(null);
            admin.setPassword(passwordEncoder.encode(adminPassword));
            admin.setStatus(AccountStatus.ACTIVE);
            admin.getRoles().add(adminRole);
            userDao.register(admin);
            System.out.println("======================================");
            System.out.println("Usuario ADMIN creado correctamente");
            System.out.println("Email: " + adminEmail);
            System.out.println("======================================");
        };
    }
}
