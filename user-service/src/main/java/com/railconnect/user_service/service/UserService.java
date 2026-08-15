package com.railconnect.user_service.service;

import com.railconnect.user_service.dto.CreateUserRequest;
import com.railconnect.user_service.dto.UpdateUserRequest;
import com.railconnect.user_service.dto.UserDto;

public interface UserService {
    UserDto createUser(CreateUserRequest request);
    UserDto getUserById(String id);
    UserDto getUserByEmail(String email);
    UserDto updateUser(String id, UpdateUserRequest request);
    UserDto updateProfilePicture(String id, String profilePictureUrl);
    void deleteUser(String id);
}
