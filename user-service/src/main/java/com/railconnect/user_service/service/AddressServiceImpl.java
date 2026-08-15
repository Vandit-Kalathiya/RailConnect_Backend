package com.railconnect.user_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.user_service.dto.AddressDto;
import com.railconnect.user_service.dto.CreateAddressRequest;
import com.railconnect.user_service.entity.Address;
import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.repository.AddressRepository;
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
public class AddressServiceImpl implements AddressService {

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;

    public AddressServiceImpl(AddressRepository addressRepository, UserRepository userRepository) {
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
    }

    @Override
    @Transactional
    @CacheEvict(value = "user_addresses", key = "#userId")
    public AddressDto addAddress(String userId, CreateAddressRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        if (request.isDefault()) {
            clearDefaultAddress(userId);
        }

        Address address = new Address(
                UUID.randomUUID().toString(),
                user,
                request.getAddressType(),
                request.getStreetAddress(),
                request.getCity(),
                request.getState(),
                request.getPostalCode(),
                request.getCountry(),
                request.isDefault()
        );

        return mapToDto(addressRepository.save(address));
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "user_addresses", key = "#userId")
    public List<AddressDto> getAddressesByUserId(String userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User", "id", userId);
        }
        return addressRepository.findByUserId(userId).stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public AddressDto getAddressById(String userId, String addressId) {
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", "id", addressId));
        return mapToDto(address);
    }

    @Override
    @Transactional
    @CacheEvict(value = "user_addresses", key = "#userId")
    public AddressDto updateAddress(String userId, String addressId, CreateAddressRequest request) {
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", "id", addressId));

        if (request.isDefault() && !address.isDefault()) {
            clearDefaultAddress(userId);
        }

        address.setAddressType(request.getAddressType());
        address.setStreetAddress(request.getStreetAddress());
        address.setCity(request.getCity());
        address.setState(request.getState());
        address.setPostalCode(request.getPostalCode());
        address.setCountry(request.getCountry());
        address.setDefault(request.isDefault());
        address.setUpdatedAt(Instant.now());

        return mapToDto(addressRepository.save(address));
    }

    @Override
    @Transactional
    @CacheEvict(value = "user_addresses", key = "#userId")
    public void deleteAddress(String userId, String addressId) {
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", "id", addressId));
        addressRepository.delete(address);
    }

    private void clearDefaultAddress(String userId) {
        addressRepository.findByUserId(userId).forEach(addr -> {
            if (addr.isDefault()) {
                addr.setDefault(false);
                addressRepository.save(addr);
            }
        });
    }

    private AddressDto mapToDto(Address address) {
        return new AddressDto(
                address.getId(),
                address.getUser().getId(),
                address.getAddressType(),
                address.getStreetAddress(),
                address.getCity(),
                address.getState(),
                address.getPostalCode(),
                address.getCountry(),
                address.isDefault(),
                address.getUpdatedAt()
        );
    }
}
