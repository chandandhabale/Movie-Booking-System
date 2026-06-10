package com.cfs.bms.service;

import com.cfs.bms.dto.MovieDto;
import com.cfs.bms.exception.ResourceNotFoundException;
import com.cfs.bms.model.Movie;
import com.cfs.bms.repository.MovieRepository;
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
public class MovieService {

    private static final Logger log = LoggerFactory.getLogger(MovieService.class);
    private final MovieRepository movieRepository;

    public MovieService(MovieRepository movieRepository) {
        this.movieRepository = movieRepository;
    }

    @CacheEvict(value = "movies", allEntries = true)
    public MovieDto createMovie(MovieDto movieDto) {
        log.info("Creating new movie: {}", movieDto.getTitle());
        Movie movie = mapToEntity(movieDto);
        Movie savedMovie = movieRepository.save(movie);
        log.info("Movie created with ID: {}", savedMovie.getId());
        return mapToDto(savedMovie);
    }

    @Cacheable(value = "movies", key = "#id")
    public MovieDto getMovieById(Long id) {
        log.info("Fetching movie by ID: {} (cache miss)", id);
        Movie movie = movieRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Movie not found with id : " + id));
        return mapToDto(movie);
    }

    @Cacheable(value = "movies", key = "'all'")
    public List<MovieDto> getAllMovies() {
        log.info("Fetching all movies (cache miss)");
        return movieRepository.findAll().stream().map(this::mapToDto).collect(Collectors.toList());
    }

    @Cacheable(value = "movies", key = "'lang_' + #language")
    public List<MovieDto> getMovieByLanguage(String language) {
        return movieRepository.findByLanguage(language).stream().map(this::mapToDto).collect(Collectors.toList());
    }

    @Cacheable(value = "movies", key = "'genre_' + #genre")
    public List<MovieDto> getMovieByGenre(String genre) {
        return movieRepository.findByGenre(genre).stream().map(this::mapToDto).collect(Collectors.toList());
    }

    public List<MovieDto> searchMovies(String title) {
        // Search is not cached because results vary with different inputs
        return movieRepository.findByTitleContaining(title).stream().map(this::mapToDto).collect(Collectors.toList());
    }

    // FIX: allEntries = true clears ALL movie cache keys (including lang_ and genre_ entries).
    // The old code only evicted the 'all' key, which meant language/genre caches went stale
    // after an update — users would see old data for up to 1 hour.
    @Caching(
        put   = { @CachePut(value = "movies", key = "#id") },
        evict = { @CacheEvict(value = "movies", allEntries = true) }
    )
    public MovieDto updateMovie(Long id, MovieDto movieDto) {
        log.info("Updating movie with ID: {}", id);
        Movie movie = movieRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Movie not found with id : " + id));
        movie.setTitle(movieDto.getTitle());
        movie.setDescription(movieDto.getDescription());
        movie.setLanguage(movieDto.getLanguage());
        movie.setGenre(movieDto.getGenre());
        movie.setDurationMins(movieDto.getDurationMins());
        movie.setReleaseDate(movieDto.getReleaseDate());
        movie.setPosterUrl(movieDto.getPosterUrl());
        return mapToDto(movieRepository.save(movie));
    }

    @CacheEvict(value = "movies", allEntries = true)
    public void deleteMovie(Long id) {
        log.info("Deleting movie with ID: {}", id);
        Movie movie = movieRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Movie not found with id : " + id));
        movieRepository.delete(movie);
    }

    private MovieDto mapToDto(Movie movie) {
        MovieDto dto = new MovieDto();
        dto.setId(movie.getId());
        dto.setTitle(movie.getTitle());
        dto.setDescription(movie.getDescription());
        dto.setLanguage(movie.getLanguage());
        dto.setGenre(movie.getGenre());
        dto.setDurationMins(movie.getDurationMins());
        dto.setReleaseDate(movie.getReleaseDate());
        dto.setPosterUrl(movie.getPosterUrl());
        return dto;
    }

    private Movie mapToEntity(MovieDto dto) {
        Movie movie = new Movie();
        movie.setTitle(dto.getTitle());
        movie.setDescription(dto.getDescription());
        movie.setLanguage(dto.getLanguage());
        movie.setGenre(dto.getGenre());
        movie.setDurationMins(dto.getDurationMins());
        movie.setReleaseDate(dto.getReleaseDate());
        movie.setPosterUrl(dto.getPosterUrl());
        return movie;
    }
}
