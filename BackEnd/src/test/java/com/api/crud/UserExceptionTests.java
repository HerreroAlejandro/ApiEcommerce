package com.api.crud;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.api.crud.DTO.LoginRequestDTO;
import com.api.crud.DTO.UserRegisterDTO;
import com.api.crud.DTO.UserUpdateRequestDTO;
import com.api.crud.config.JWTUtil;
import com.api.crud.config.ModelMapperConfig;
import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.exceptions.UnauthenticatedException;
import com.api.crud.models.entity.UserModel;
import com.api.crud.repositories.RoleDao;
import com.api.crud.repositories.UserDao;
import com.api.crud.services.EmailVerificationService;
import com.api.crud.services.UserAuthenticationService;
import com.api.crud.services.UserProfileService;

import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

class UserExceptionTests {

    @Test
    void invalidCredentialsDoNotDiscloseWhetherTheUserExists() {
        UserDao users = mock(UserDao.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        var service = authentication(users, encoder);
        LoginRequestDTO request = new LoginRequestDTO();
        request.setEmail("client@example.com");
        request.setPassword("wrong-password");
        when(users.getUserByEmail(request.getEmail())).thenReturn(Optional.empty());
        String missing =
                assertThrows(UnauthenticatedException.class, () -> service.login(request))
                        .getMessage();
        UserModel user = new UserModel();
        user.setPassword("stored-hash");
        when(users.getUserByEmail(request.getEmail())).thenReturn(Optional.of(user));
        String incorrect =
                assertThrows(UnauthenticatedException.class, () -> service.login(request))
                        .getMessage();
        assertEquals(missing, incorrect);
    }

    @Test
    void duplicateRegistrationIsRejectedBeforeWriting() {
        UserDao users = mock(UserDao.class);
        var service = authentication(users, mock(PasswordEncoder.class));
        UserRegisterDTO request = new UserRegisterDTO();
        request.setEmail("client@example.com");
        when(users.getUserByEmail(request.getEmail())).thenReturn(Optional.of(new UserModel()));
        assertThrows(BusinessConflictException.class, () -> service.register(request));
        verify(users, never()).register(any());
    }

    @Test
    void profilePatchAppliesOnlyProvidedFieldsBeforeUpdatingTheEntity() {
        UserDao users = mock(UserDao.class);
        UserModel user = new UserModel();
        user.setEmail("client@example.com");
        user.setFirstName("Ana");
        user.setLastName("Gomez");
        user.setPhone("1123456789");
        when(users.getUserByEmail(user.getEmail())).thenReturn(Optional.of(user));
        var profile = new UserProfileService(users, new ModelMapperConfig().modelMapper());

        var result = profile.updateMyProfile(user.getEmail(), new UserUpdateRequestDTO("Luisa", null, null));

        assertEquals("Luisa", result.getFirstName());
        assertEquals("Gomez", result.getLastName());
        assertEquals("1123456789", result.getPhone());
        verify(users).update(user);
    }

    private UserAuthenticationService authentication(UserDao users, PasswordEncoder encoder) {
        return new UserAuthenticationService(
                users, mock(RoleDao.class), mock(JWTUtil.class), mock(ModelMapper.class), encoder,
                mock(EmailVerificationService.class));
    }
}
