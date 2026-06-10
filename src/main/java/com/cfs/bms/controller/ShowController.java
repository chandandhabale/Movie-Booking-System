package com.cfs.bms.controller;

import com.cfs.bms.dto.ShowDto;
import com.cfs.bms.service.ShowService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/shows")
public class ShowController {

    private static final Logger log = LoggerFactory.getLogger(ShowController.class);
    private final ShowService showService;

    public ShowController(ShowService showService) {
        this.showService = showService;
    }

    @PostMapping
    public ResponseEntity<ShowDto> createShow(@RequestBody ShowDto showDto) {
        log.info("POST /api/shows - Creating new show");
        ShowDto createdShow = showService.createShow(showDto);
        log.info("Show created successfully with ID: {}", createdShow.getId());
        return new ResponseEntity<>(createdShow, HttpStatus.CREATED);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ShowDto> getShowById(@PathVariable Long id) {
        log.info("GET /api/shows/{} - Fetching show by ID", id);
        ShowDto show = showService.getShowById(id);
        log.debug("Found show: {} with ID: {}", show.getMovie().getTitle(), id);
        return ResponseEntity.ok(show);
    }

    @GetMapping
    public ResponseEntity<List<ShowDto>> getAllShows() {
        log.info("GET /api/shows - Fetching all shows");
        List<ShowDto> shows = showService.getAllShows();
        log.info("Retrieved {} shows", shows.size());
        return ResponseEntity.ok(shows);
    }

    @GetMapping("/movie/{movieId}")
    public ResponseEntity<List<ShowDto>> getShowsByMovie(@PathVariable Long movieId) {
        log.info("GET /api/shows/movie/{} - Fetching shows by movie", movieId);
        List<ShowDto> shows = showService.getShowsByMovie(movieId);
        log.info("Found {} shows for movie ID: {}", shows.size(), movieId);
        return ResponseEntity.ok(shows);
    }

    @GetMapping("/movie/{movieId}/city/{city}")
    public ResponseEntity<List<ShowDto>> getShowsByMovieAndCity(
            @PathVariable Long movieId, 
            @PathVariable String city) {
        log.info("GET /api/shows/movie/{}/city/{} - Fetching shows by movie and city", movieId, city);
        List<ShowDto> shows = showService.getShowsByMovieAndCity(movieId, city);
        log.info("Found {} shows for movie ID: {} in city: {}", shows.size(), movieId, city);
        return ResponseEntity.ok(shows);
    }

    @GetMapping("/date-range")
    public ResponseEntity<List<ShowDto>> getShowsByDateRange(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        log.info("GET /api/shows/date-range - Fetching shows between {} and {}", start, end);
        List<ShowDto> shows = showService.getShowsByDateRange(start, end);
        log.info("Found {} shows in date range", shows.size());
        return ResponseEntity.ok(shows);
    }
}