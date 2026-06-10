package com.cfs.bms.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "rate-limit")
public class RateLimitProperties {
    private Limit booking = new Limit(10, 10, 1);
    private Limit api = new Limit(100, 100, 1);

    public Limit getBooking() { return booking; }
    public void setBooking(Limit booking) { this.booking = booking; }
    public Limit getApi() { return api; }
    public void setApi(Limit api) { this.api = api; }

    public static class Limit {
        private long capacity;
        private long refillTokens;
        private long refillPeriodMinutes;

        public Limit() {}
        public Limit(long capacity, long refillTokens, long refillPeriodMinutes) {
            this.capacity = capacity;
            this.refillTokens = refillTokens;
            this.refillPeriodMinutes = refillPeriodMinutes;
        }

        public long getCapacity() { return capacity; }
        public void setCapacity(long capacity) { this.capacity = capacity; }
        public long getRefillTokens() { return refillTokens; }
        public void setRefillTokens(long refillTokens) { this.refillTokens = refillTokens; }
        public long getRefillPeriodMinutes() { return refillPeriodMinutes; }
        public void setRefillPeriodMinutes(long refillPeriodMinutes) { this.refillPeriodMinutes = refillPeriodMinutes; }
    }
}
