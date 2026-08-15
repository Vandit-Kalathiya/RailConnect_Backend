package com.railconnect.user_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.user_service.dto.CreatePassengerRequest;
import com.railconnect.user_service.dto.PassengerDto;
import com.railconnect.user_service.entity.Passenger;
import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.event.UserEventPublisher;
import com.railconnect.user_service.repository.PassengerRepository;
import com.railconnect.user_service.repository.UserRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class PassengerServiceImpl implements PassengerService {

    private final PassengerRepository passengerRepository;
    private final UserRepository userRepository;
    private final UserEventPublisher eventPublisher;

    public PassengerServiceImpl(PassengerRepository passengerRepository,
                                UserRepository userRepository,
                                UserEventPublisher eventPublisher) {
        this.passengerRepository = passengerRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    @CacheEvict(value = "user_passengers", key = "#userId")
    public PassengerDto addPassenger(String userId, CreatePassengerRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        Passenger passenger = new Passenger(UUID.randomUUID().toString(), user, request.getFullName(), request.getAge(), request.getGender());
        passenger.setBerthPreference(request.getBerthPreference());
        passenger.setFoodPreference(request.getFoodPreference());

        Passenger saved = passengerRepository.save(passenger);
        PassengerDto dto = mapToDto(saved);
        eventPublisher.publishPassengerAdded(userId, dto);

        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "user_passengers", key = "#userId")
    public List<PassengerDto> getPassengersByUserId(String userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User", "id", userId);
        }
        return passengerRepository.findByUserId(userId).stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public PassengerDto getPassengerById(String userId, String passengerId) {
        Passenger passenger = passengerRepository.findByIdAndUserId(passengerId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Passenger", "id", passengerId));
        return mapToDto(passenger);
    }

    @Override
    @Transactional
    @CacheEvict(value = "user_passengers", key = "#userId")
    public PassengerDto updatePassenger(String userId, String passengerId, CreatePassengerRequest request) {
        Passenger passenger = passengerRepository.findByIdAndUserId(passengerId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Passenger", "id", passengerId));

        passenger.setFullName(request.getFullName());
        passenger.setAge(request.getAge());
        passenger.setGender(request.getGender());
        passenger.setBerthPreference(request.getBerthPreference());
        passenger.setFoodPreference(request.getFoodPreference());
        passenger.setUpdatedAt(Instant.now());

        return mapToDto(passengerRepository.save(passenger));
    }

    @Override
    @Transactional
    @CacheEvict(value = "user_passengers", key = "#userId")
    public void deletePassenger(String userId, String passengerId) {
        Passenger passenger = passengerRepository.findByIdAndUserId(passengerId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Passenger", "id", passengerId));
        passengerRepository.delete(passenger);
    }

    private PassengerDto mapToDto(Passenger passenger) {
        return new PassengerDto(
                passenger.getId(),
                passenger.getUser().getId(),
                passenger.getFullName(),
                passenger.getAge(),
                passenger.getGender(),
                passenger.getBerthPreference(),
                passenger.getFoodPreference(),
                passenger.isSeniorCitizen(),
                passenger.getCreatedAt(),
                passenger.getUpdatedAt()
        );
    }
}
