package com.railconnect.user_service.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.user_service.dto.AddressDto;
import com.railconnect.user_service.dto.CreateAddressRequest;
import com.railconnect.user_service.service.AddressService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users/{userId}/addresses")
public class AddressController {

    private final AddressService addressService;

    public AddressController(AddressService addressService) {
        this.addressService = addressService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AddressDto>> addAddress(
            @PathVariable String userId,
            @Valid @RequestBody CreateAddressRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        AddressDto dto = addressService.addAddress(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Address added successfully", correlationId));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<AddressDto>>> getAddresses(
            @PathVariable String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        List<AddressDto> list = addressService.getAddressesByUserId(userId);
        return ResponseEntity.ok(ApiResponse.success(list, "Addresses retrieved successfully", correlationId));
    }

    @GetMapping("/{addressId}")
    public ResponseEntity<ApiResponse<AddressDto>> getAddressById(
            @PathVariable String userId,
            @PathVariable String addressId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        AddressDto dto = addressService.getAddressById(userId, addressId);
        return ResponseEntity.ok(ApiResponse.success(dto, "Address details retrieved successfully", correlationId));
    }

    @PutMapping("/{addressId}")
    public ResponseEntity<ApiResponse<AddressDto>> updateAddress(
            @PathVariable String userId,
            @PathVariable String addressId,
            @Valid @RequestBody CreateAddressRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        AddressDto dto = addressService.updateAddress(userId, addressId, request);
        return ResponseEntity.ok(ApiResponse.success(dto, "Address updated successfully", correlationId));
    }

    @DeleteMapping("/{addressId}")
    public ResponseEntity<ApiResponse<Void>> deleteAddress(
            @PathVariable String userId,
            @PathVariable String addressId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        addressService.deleteAddress(userId, addressId);
        return ResponseEntity.ok(ApiResponse.success(null, "Address deleted successfully", correlationId));
    }
}

