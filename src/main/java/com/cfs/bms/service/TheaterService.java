package com.cfs.bms.service;

import com.cfs.bms.dto.TheaterDto;
import com.cfs.bms.exception.ResourceNotFoundException;
import com.cfs.bms.model.Theater;
import com.cfs.bms.repository.TheaterRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class TheaterService {

    private static final Logger log = LoggerFactory.getLogger(TheaterService.class);
    private final TheaterRepository theaterRepository;

    public TheaterService(TheaterRepository theaterRepository) {
        this.theaterRepository = theaterRepository;
    }

    // FIX: TheaterService had NO caching at all, even though a "theaters" cache with
    // a 2-hour TTL was configured in RedisConfig. All these annotations are new.

    @CacheEvict(value = "theaters", allEntries = true)
    public TheaterDto createTheater(TheaterDto theaterDto) {
        log.info("Creating new theater: {} in city: {}", theaterDto.getName(), theaterDto.getCity());
        Theater theater = mapToEntity(theaterDto);
        Theater savedTheater = theaterRepository.save(theater);
        log.info("Theater created successfully with ID: {}", savedTheater.getId());
        return mapToDto(savedTheater);
    }

    @Cacheable(value = "theaters", key = "#id")
    public TheaterDto getTheaterById(Long id) {
        log.info("Fetching theater by ID: {} (cache miss)", id);
        Theater theater = theaterRepository.findById(id)
                .orElseThrow(() -> {
                    log.error("Theater not found with ID: {}", id);
                    return new ResourceNotFoundException("Theater not found with id: " + id);
                });
        log.debug("Found theater: {} in city: {}", theater.getName(), theater.getCity());
        return mapToDto(theater);
    }

    @Cacheable(value = "theaters", key = "'all'")
    public List<TheaterDto> getAllTheaters() {
        log.info("Fetching all theaters (cache miss)");
        List<Theater> theaters = theaterRepository.findAll();
        log.info("Retrieved {} theaters from database", theaters.size());
        return theaters.stream().map(this::mapToDto).collect(Collectors.toList());
    }

    @Cacheable(value = "theaters", key = "'city_' + #city")
    public List<TheaterDto> getAllTheaterByCity(String city) {
        log.info("Fetching theaters in city: {} (cache miss)", city);
        List<Theater> theaters = theaterRepository.findByCity(city);
        log.info("Found {} theaters in city: {}", theaters.size(), city);
        return theaters.stream().map(this::mapToDto).collect(Collectors.toList());
    }

    @Caching(
        put   = { @CachePut(value = "theaters", key = "#id") },
        evict = { @CacheEvict(value = "theaters", allEntries = true) }
    )
    public TheaterDto updateTheater(Long id, TheaterDto theaterDto) {
        log.info("Updating theater with ID: {}", id);
        Theater theater = theaterRepository.findById(id)
                .orElseThrow(() -> {
                    log.error("Theater not found for update with ID: {}", id);
                    return new ResourceNotFoundException("Theater not found with id: " + id);
                });

        theater.setName(theaterDto.getName());
        theater.setAddress(theaterDto.getAddress());
        theater.setCity(theaterDto.getCity());
        theater.setTotalScreens(theaterDto.getTotalScreens());

        Theater updatedTheater = theaterRepository.save(theater);
        log.info("Theater updated successfully with ID: {}", id);
        return mapToDto(updatedTheater);
    }

    @CacheEvict(value = "theaters", allEntries = true)
    public void deleteTheater(Long id) {
        log.info("Deleting theater with ID: {}", id);
        Theater theater = theaterRepository.findById(id)
                .orElseThrow(() -> {
                    log.error("Theater not found for deletion with ID: {}", id);
                    return new ResourceNotFoundException("Theater not found with id: " + id);
                });
        theaterRepository.delete(theater);
        log.info("Theater deleted successfully with ID: {}", id);
    }

    private TheaterDto mapToDto(Theater theater) {
        log.trace("Mapping theater entity to DTO for theater: {}", theater.getName());
        TheaterDto theaterDto = new TheaterDto();
        theaterDto.setId(theater.getId());
        theaterDto.setName(theater.getName());
        theaterDto.setCity(theater.getCity());
        theaterDto.setAddress(theater.getAddress());
        theaterDto.setTotalScreens(theater.getTotalScreens());
        return theaterDto;
    }

    private Theater mapToEntity(TheaterDto theaterDto) {
        log.trace("Mapping theater DTO to entity for theater: {}", theaterDto.getName());
        Theater theater = new Theater();
        theater.setName(theaterDto.getName());
        theater.setAddress(theaterDto.getAddress());
        theater.setCity(theaterDto.getCity());
        theater.setTotalScreens(theaterDto.getTotalScreens());
        return theater;
    }
}
