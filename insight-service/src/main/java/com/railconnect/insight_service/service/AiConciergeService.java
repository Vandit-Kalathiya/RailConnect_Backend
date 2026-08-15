package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.ChatRequest;
import com.railconnect.insight_service.dto.ChatResponse;

public interface AiConciergeService {
    ChatResponse chat(String userId, ChatRequest request);
}
