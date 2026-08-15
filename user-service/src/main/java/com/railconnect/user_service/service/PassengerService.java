package com.railconnect.user_service.service;

import com.railconnect.user_service.dto.CreatePassengerRequest;
import com.railconnect.user_service.dto.PassengerDto;

import java.util.List;

public interface PassengerService {
    PassengerDto addPassenger(String userId, CreatePassengerRequest request);
    List<PassengerDto> getPassengersByUserId(String userId);
    PassengerDto getPassengerById(String userId, String passengerId);
    PassengerDto updatePassenger(String userId, String passengerId, CreatePassengerRequest request);
    void deletePassenger(String userId, String passengerId);
}
