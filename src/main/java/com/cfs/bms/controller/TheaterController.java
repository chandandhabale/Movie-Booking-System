package com.cfs.bms.controller;

import com.cfs.bms.dto.TheaterDto;
import com.cfs.bms.service.TheaterService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/theaters")
public class TheaterController {

    private static final Logger log = LoggerFactory.getLogger(TheaterController.class);
    private final TheaterService theaterService;

    public TheaterController(TheaterService theaterService) {
        this.theaterService = theaterService;
    }

    @PostMapping
    public ResponseEntity<TheaterDto> createTheater(@Valid @RequestBody TheaterDto theaterDto) {
        log.info("POST /api/theaters - Creating new theater: {} in city: {}", 
                theaterDto.getName(), theaterDto.getCity());
        TheaterDto createdTheater = theaterService.createTheater(theaterDto);
        log.info("Theater created successfully with ID: {}", createdTheater.getId());
        return new ResponseEntity<>(createdTheater, HttpStatus.CREATED);
    }

    @GetMapping("/{id}")
    public ResponseEntity<TheaterDto> getTheaterById(@PathVariable Long id) {
        log.info("GET /api/theaters/{} - Fetching theater by ID", id);
        TheaterDto theater = theaterService.getTheaterById(id);
        log.debug("Theater found: {} in city: {}", theater.getName(), theater.getCity());
        return ResponseEntity.ok(theater);
    }

    @GetMapping
    public ResponseEntity<List<TheaterDto>> getAllTheaters() {
        log.info("GET /api/theaters - Fetching all theaters");
        List<TheaterDto> theaters = theaterService.getAllTheaters();
        log.info("Retrieved {} theaters from database", theaters.size());
        return ResponseEntity.ok(theaters);
    }

    @GetMapping("/city/{city}")
    public ResponseEntity<List<TheaterDto>> getTheatersByCity(@PathVariable String city) {
        log.info("GET /api/theaters/city/{} - Fetching theaters by city", city);
        List<TheaterDto> theaters = theaterService.getAllTheaterByCity(city);
        log.info("Found {} theaters in city: {}", theaters.size(), city);
        return ResponseEntity.ok(theaters);
    }

    @PutMapping("/{id}")
    public ResponseEntity<TheaterDto> updateTheater(@PathVariable Long id, @Valid @RequestBody TheaterDto theaterDto) {
        log.info("PUT /api/theaters/{} - Updating theater information", id);
        TheaterDto updatedTheater = theaterService.updateTheater(id, theaterDto);
        log.info("Theater with ID: {} updated successfully", id);
        return ResponseEntity.ok(updatedTheater);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTheater(@PathVariable Long id) {
        log.info("DELETE /api/theaters/{} - Deleting theater", id);
        theaterService.deleteTheater(id);
        log.info("Theater deleted successfully with ID: {}", id);
        return ResponseEntity.noContent().build();
    }
}