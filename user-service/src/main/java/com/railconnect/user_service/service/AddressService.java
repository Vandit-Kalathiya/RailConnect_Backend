package com.railconnect.user_service.service;

import com.railconnect.user_service.dto.AddressDto;
import com.railconnect.user_service.dto.CreateAddressRequest;

import java.util.List;

public interface AddressService {
    AddressDto addAddress(String userId, CreateAddressRequest request);
    List<AddressDto> getAddressesByUserId(String userId);
    AddressDto getAddressById(String userId, String addressId);
    AddressDto updateAddress(String userId, String addressId, CreateAddressRequest request);
    void deleteAddress(String userId, String addressId);
}
