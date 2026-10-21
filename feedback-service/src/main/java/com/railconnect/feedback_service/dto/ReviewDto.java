package com.railconnect.feedback_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReviewDto {
    private String id;
    private String userId;
    private String bookingId;
    private String trainId;
    private int overallRating;
    private Integer punctualityRating;
    private Integer cleanlinessRating;
    private Integer foodRating;
    private Integer staffRating;
    private String title;
    private String comment;
    private String sentiment;
    private String moderationStatus;
    private Instant createdAt;
}
