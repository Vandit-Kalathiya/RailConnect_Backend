package com.railconnect.train_catalog_service.service;

import com.railconnect.train_catalog_service.dto.WaitlistStatusResponse;

public interface WaitlistService {
    WaitlistStatusResponse getWaitlistStatusByPnr(String pnr);
    WaitlistStatusResponse getRacStatusByPnr(String pnr);
}
