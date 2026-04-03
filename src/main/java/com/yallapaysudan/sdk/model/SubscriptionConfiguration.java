package com.yallapaysudan.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Configuration for subscription billing cycles.
 */
public class SubscriptionConfiguration {

    @JsonProperty("interval")
    private Interval interval;

    @JsonProperty("intervalCycle")
    private int intervalCycle;

    @JsonProperty("totalCycles")
    private Integer totalCycles; // nullable

    // Constructors
    public SubscriptionConfiguration() {}

    public SubscriptionConfiguration(Interval interval, int intervalCycle, Integer totalCycles) {
        this.interval = interval;
        this.intervalCycle = intervalCycle;
        this.totalCycles = totalCycles;
    }

    // Getters and Setters
    public Interval getInterval() {
        return interval;
    }

    public void setInterval(Interval interval) {
        this.interval = interval;
    }

    public int getIntervalCycle() {
        return intervalCycle;
    }

    public void setIntervalCycle(int intervalCycle) {
        this.intervalCycle = intervalCycle;
    }

    public Integer getTotalCycles() {
        return totalCycles;
    }

    public void setTotalCycles(Integer totalCycles) {
        this.totalCycles = totalCycles;
    }

    public enum Interval {
        DAY, MONTH, YEAR
    }
}