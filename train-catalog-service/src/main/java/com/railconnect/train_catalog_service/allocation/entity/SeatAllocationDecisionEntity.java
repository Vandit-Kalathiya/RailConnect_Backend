package com.railconnect.train_catalog_service.allocation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "seat_allocation_decisions")
public class SeatAllocationDecisionEntity {

    @Id
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "allocation_id", nullable = false)
    private SeatAllocationEntity allocation;

    @Column(name = "passenger_id", nullable = false)
    private String passengerId;

    @Column(name = "chosen_seat_id")
    private String chosenSeatId;

    @Column(name = "total_score", nullable = false)
    private double totalScore;

    @Column(name = "score_breakdown", columnDefinition = "TEXT")
    private String scoreBreakdown;

    @Column(name = "reasons", columnDefinition = "TEXT")
    private String reasons;

    @Column(name = "trade_offs", columnDefinition = "TEXT")
    private String tradeOffs;

    @Column(name = "strategy_used", nullable = false)
    private String strategyUsed;

    public SeatAllocationDecisionEntity() {}

    public SeatAllocationDecisionEntity(
        String id, SeatAllocationEntity allocation, String passengerId, String chosenSeatId,
        double totalScore, String scoreBreakdown, String reasons, String tradeOffs, String strategyUsed
    ) {
        this.id = id;
        this.allocation = allocation;
        this.passengerId = passengerId;
        this.chosenSeatId = chosenSeatId;
        this.totalScore = totalScore;
        this.scoreBreakdown = scoreBreakdown;
        this.reasons = reasons;
        this.tradeOffs = tradeOffs;
        this.strategyUsed = strategyUsed;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public SeatAllocationEntity getAllocation() {
        return allocation;
    }

    public void setAllocation(SeatAllocationEntity allocation) {
        this.allocation = allocation;
    }

    public String getPassengerId() {
        return passengerId;
    }

    public void setPassengerId(String passengerId) {
        this.passengerId = passengerId;
    }

    public String getChosenSeatId() {
        return chosenSeatId;
    }

    public void setChosenSeatId(String chosenSeatId) {
        this.chosenSeatId = chosenSeatId;
    }

    public double getTotalScore() {
        return totalScore;
    }

    public void setTotalScore(double totalScore) {
        this.totalScore = totalScore;
    }

    public String getScoreBreakdown() {
        return scoreBreakdown;
    }

    public void setScoreBreakdown(String scoreBreakdown) {
        this.scoreBreakdown = scoreBreakdown;
    }

    public String getReasons() {
        return reasons;
    }

    public void setReasons(String reasons) {
        this.reasons = reasons;
    }

    public String getTradeOffs() {
        return tradeOffs;
    }

    public void setTradeOffs(String tradeOffs) {
        this.tradeOffs = tradeOffs;
    }

    public String getStrategyUsed() {
        return strategyUsed;
    }

    public void setStrategyUsed(String strategyUsed) {
        this.strategyUsed = strategyUsed;
    }
}
