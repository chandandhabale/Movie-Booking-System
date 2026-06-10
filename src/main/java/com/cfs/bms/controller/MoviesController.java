package com.cfs.bms.controller;

import com.cfs.bms.dto.MovieDto;
import com.cfs.bms.service.MovieService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/movies")
public class MoviesController {

    private static final Logger log = LoggerFactory.getLogger(MoviesController.class);
    private final MovieService movieService;

    public MoviesController(MovieService movieService) {
        this.movieService = movieService;
    }

    @PostMapping
    public ResponseEntity<MovieDto> createMovie(@Valid @RequestBody MovieDto movieDto) {
        log.info("POST /api/movies - Creating new movie: {}", movieDto.getTitle());
        MovieDto createdMovie = movieService.createMovie(movieDto);
        log.info("Movie created successfully with ID: {}", createdMovie.getId());
        return new ResponseEntity<>(createdMovie, HttpStatus.CREATED);
    }

    @GetMapping("/{id}")
    public ResponseEntity<MovieDto> getMovieById(@PathVariable Long id) {
        log.info("GET /api/movies/{} - Fetching movie by ID", id);
        MovieDto movie = movieService.getMovieById(id);
        log.debug("Returning movie: {}", movie.getTitle());
        return ResponseEntity.ok(movie);
    }

    @GetMapping
    public ResponseEntity<List<MovieDto>> getAllMovies() {
        log.info("GET /api/movies - Fetching all movies");
        List<MovieDto> movies = movieService.getAllMovies();
        log.info("Returning {} movies", movies.size());
        return ResponseEntity.ok(movies);
    }

    // FIXED: Move search endpoint BEFORE the /{id} endpoint to avoid conflict
    @GetMapping("/search")
    public ResponseEntity<List<MovieDto>> searchMovies(@RequestParam String title) {
        log.info("GET /api/movies/search?title={} - Searching movies", title);
        List<MovieDto> movies = movieService.searchMovies(title);
        log.info("Found {} movies matching search: {}", movies.size(), title);
        return ResponseEntity.ok(movies);
    }

    @GetMapping("/language/{language}")
    public ResponseEntity<List<MovieDto>> getMoviesByLanguage(@PathVariable String language) {
        log.info("GET /api/movies/language/{} - Fetching movies by language", language);
        List<MovieDto> movies = movieService.getMovieByLanguage(language);
        log.info("Returning {} movies with language: {}", movies.size(), language);
        return ResponseEntity.ok(movies);
    }

    @GetMapping("/genre/{genre}")
    public ResponseEntity<List<MovieDto>> getMoviesByGenre(@PathVariable String genre) {
        log.info("GET /api/movies/genre/{} - Fetching movies by genre", genre);
        List<MovieDto> movies = movieService.getMovieByGenre(genre);
        log.info("Returning {} movies with genre: {}", movies.size(), genre);
        return ResponseEntity.ok(movies);
    }

    @PutMapping("/{id}")
    public ResponseEntity<MovieDto> updateMovie(@PathVariable Long id, @RequestBody MovieDto movieDto) {
        log.info("PUT /api/movies/{} - Updating movie", id);
        MovieDto updatedMovie = movieService.updateMovie(id, movieDto);
        log.info("Movie updated successfully with ID: {}", id);
        return ResponseEntity.ok(updatedMovie);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteMovie(@PathVariable Long id) {
        log.info("DELETE /api/movies/{} - Deleting movie", id);
        movieService.deleteMovie(id);
        log.info("Movie deleted successfully with ID: {}", id);
        return ResponseEntity.noContent().build();
    }
}