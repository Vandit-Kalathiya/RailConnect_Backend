package com.railconnect.train_catalog_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.train_catalog_service.dto.WaitlistStatusResponse;
import com.railconnect.train_catalog_service.entity.WaitlistEntry;
import com.railconnect.train_catalog_service.repository.WaitlistEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class WaitlistServiceImpl implements WaitlistService {

    private final WaitlistEntryRepository waitlistRepository;

    public WaitlistServiceImpl(WaitlistEntryRepository waitlistRepository) {
        this.waitlistRepository = waitlistRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public WaitlistStatusResponse getWaitlistStatusByPnr(String pnr) {
        List<WaitlistEntry> entries = waitlistRepository.findByPnr(pnr);
        if (entries.isEmpty()) {
            throw new ResourceNotFoundException("Waitlist Entry", "pnr", pnr);
        }

        WaitlistEntry first = entries.get(0);
        List<WaitlistStatusResponse.PassengerWaitlistStatus> passengerStatuses = entries.stream()
                .map(e -> new WaitlistStatusResponse.PassengerWaitlistStatus(
                        e.getPassengerId(),
                        e.getPassengerName(),
                        e.getEntryType(),
                        e.getPosition(),
                        e.getStatus()
                ))
                .collect(Collectors.toList());

        return new WaitlistStatusResponse(
                pnr,
                first.getTrainId(),
                first.getTravelDate(),
                first.getTravelClass(),
                passengerStatuses
        );
    }

    @Override
    @Transactional(readOnly = true)
    public WaitlistStatusResponse getRacStatusByPnr(String pnr) {
        return getWaitlistStatusByPnr(pnr);
    }
}
