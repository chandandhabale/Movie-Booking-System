package com.cfs.bms.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "cache.ttl")
public class CacheTtlProperties {
    private long movies = 3600;
    private long shows = 1800;
    private long seats = 300;
    private long theaters = 7200;

    public long getMovies() { return movies; }
    public void setMovies(long movies) { this.movies = movies; }
    public long getShows() { return shows; }
    public void setShows(long shows) { this.shows = shows; }
    public long getSeats() { return seats; }
    public void setSeats(long seats) { this.seats = seats; }
    public long getTheaters() { return theaters; }
    public void setTheaters(long theaters) { this.theaters = theaters; }
}
