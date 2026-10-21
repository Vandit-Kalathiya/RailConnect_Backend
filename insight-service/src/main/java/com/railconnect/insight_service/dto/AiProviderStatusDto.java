package com.railconnect.insight_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiProviderStatusDto {

    private String activeProvider;
    private String activeModel;
    private boolean geminiEnabled;
    private boolean geminiAvailable;
    private String geminiModel;
    private boolean openaiEnabled;
    private boolean openaiAvailable;
    private String openaiModel;
    private String priorityRule;
    private Map<String, Object> details;
}
