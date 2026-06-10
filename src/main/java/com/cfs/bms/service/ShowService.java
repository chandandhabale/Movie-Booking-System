package com.cfs.bms.service;

import com.cfs.bms.dto.*;
import com.cfs.bms.exception.ResourceNotFoundException;
import com.cfs.bms.model.*;
import com.cfs.bms.repository.MovieRepository;
import com.cfs.bms.repository.ScreenRepository;
import com.cfs.bms.repository.ShowRepository;
import com.cfs.bms.repository.ShowSeatRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ShowService {

    private static final Logger log = LoggerFactory.getLogger(ShowService.class);
    private final MovieRepository movieRepository;
    private final ScreenRepository screenRepository;
    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;

    public ShowService(MovieRepository movieRepository, ScreenRepository screenRepository,
                      ShowRepository showRepository, ShowSeatRepository showSeatRepository) {
        this.movieRepository = movieRepository;
        this.screenRepository = screenRepository;
        this.showRepository = showRepository;
        this.showSeatRepository = showSeatRepository;
    }

    public ShowDto createShow(ShowDto showDto) {
        log.info("Creating new show for movie: {} at screen: {}",
                showDto.getMovie().getTitle(), showDto.getScreen().getName());

        Show show = new Show();
        Movie movie = movieRepository.findById(showDto.getMovie().getId())
                .orElseThrow(() -> {
                    log.error("Movie not found with ID: {}", showDto.getMovie().getId());
                    return new ResourceNotFoundException("Movie Not Found");
                });

        Screen screen = screenRepository.findById(showDto.getScreen().getId())
                .orElseThrow(() -> {
                    log.error("Screen not found with ID: {}", showDto.getScreen().getId());
                    return new ResourceNotFoundException("Screen Not Found");
                });

        show.setMovie(movie);
        show.setScreen(screen);
        show.setStartTime(showDto.getStartTime());
        show.setEndTime(showDto.getEndTime());

        Show savedShow = showRepository.save(show);
        log.info("Show created successfully with ID: {} for movie: {}",
                savedShow.getId(), movie.getTitle());

        List<ShowSeat> availableSeats = showSeatRepository.findByShowIdAndStatus(savedShow.getId(), ShowSeatStatus.AVAILABLE);
        log.debug("Found {} available seats for show ID: {}", availableSeats.size(), savedShow.getId());

        return mapToDto(savedShow, availableSeats);
    }

    public ShowDto getShowById(Long id) {
        log.info("Fetching show by ID: {}", id);
        Show show = showRepository.findById(id)
                .orElseThrow(() -> {
                    log.error("Show not found with ID: {}", id);
                    return new ResourceNotFoundException("Show not found with id: " + id);
                });
        List<ShowSeat> availableSeats = showSeatRepository.findByShowIdAndStatus(show.getId(), ShowSeatStatus.AVAILABLE);
        log.debug("Found show: {} with {} available seats", show.getMovie().getTitle(), availableSeats.size());
        return mapToDto(show, availableSeats);
    }

    public List<ShowDto> getAllShows() {
        log.info("Fetching all shows");
        List<Show> shows = showRepository.findAll();
        log.info("Retrieved {} shows from database", shows.size());
        // FIX: Fetch all seats in ONE query instead of one query per show (N+1 problem)
        return mapShowsWithBatchSeats(shows);
    }

    public List<ShowDto> getShowsByMovie(Long movieId) {
        log.info("Fetching shows for movie ID: {}", movieId);
        List<Show> shows = showRepository.findByMovieId(movieId);
        log.info("Found {} shows for movie ID: {}", shows.size(), movieId);
        // FIX: batch seat fetch
        return mapShowsWithBatchSeats(shows);
    }

    public List<ShowDto> getShowsByMovieAndCity(Long movieId, String city) {
        log.info("Fetching shows for movie ID: {} in city: {}", movieId, city);
        List<Show> shows = showRepository.findByMovie_IdAndScreen_Theater_City(movieId, city);
        log.info("Found {} shows for movie ID: {} in city: {}", shows.size(), movieId, city);
        // FIX: batch seat fetch
        return mapShowsWithBatchSeats(shows);
    }

    public List<ShowDto> getShowsByDateRange(LocalDateTime startDate, LocalDateTime endDate) {
        log.info("Fetching shows between {} and {}", startDate, endDate);
        List<Show> shows = showRepository.findByStartTimeBetween(startDate, endDate);
        log.info("Found {} shows in the specified date range", shows.size());
        // FIX: batch seat fetch
        return mapShowsWithBatchSeats(shows);
    }

    /**
     * FIX: Replaces the old approach which called showSeatRepository once per show (N+1 queries).
     * Now fetches ALL available seats for all shows in a single DB query, then groups them in memory.
     * Example: 50 shows used to cause 51 queries. Now it is always exactly 2 queries.
     */
    private List<ShowDto> mapShowsWithBatchSeats(List<Show> shows) {
        if (shows.isEmpty()) return List.of();

        List<Long> showIds = shows.stream().map(Show::getId).toList();

        // One single query for all seats across all shows
        List<ShowSeat> allSeats = showSeatRepository.findByShowIdInAndStatus(showIds, ShowSeatStatus.AVAILABLE);

        // Group seats by their show ID in memory
        Map<Long, List<ShowSeat>> seatsByShowId = allSeats.stream()
                .collect(Collectors.groupingBy(seat -> seat.getShow().getId()));

        return shows.stream()
                .map(show -> mapToDto(show, seatsByShowId.getOrDefault(show.getId(), List.of())))
                .collect(Collectors.toList());
    }

    private ShowDto mapToDto(Show show, List<ShowSeat> availableSeats) {
        log.trace("Mapping show entity to DTO for show ID: {}", show.getId());
        ShowDto showDto = new ShowDto();
        showDto.setId(show.getId());
        showDto.setStartTime(show.getStartTime());
        showDto.setEndTime(show.getEndTime());

        showDto.setMovie(new MovieDto(
                show.getMovie().getId(),
                show.getMovie().getTitle(),
                show.getMovie().getDescription(),
                show.getMovie().getLanguage(),
                show.getMovie().getGenre(),
                show.getMovie().getDurationMins(),
                show.getMovie().getReleaseDate(),
                show.getMovie().getPosterUrl()
        ));

        TheaterDto theaterDto = new TheaterDto(
                show.getScreen().getTheater().getId(),
                show.getScreen().getTheater().getName(),
                show.getScreen().getTheater().getAddress(),
                show.getScreen().getTheater().getCity(),
                show.getScreen().getTheater().getTotalScreens()
        );

        showDto.setScreen(new ScreenDto(
                show.getScreen().getId(),
                show.getScreen().getName(),
                show.getScreen().getTotalSeats(),
                theaterDto
        ));

        List<ShowSeatDto> seatDtos = availableSeats.stream()
                .map(seat -> {
                    ShowSeatDto seatDto = new ShowSeatDto();
                    seatDto.setId(seat.getId());
                    seatDto.setStatus(seat.getStatus().name());
                    seatDto.setPrice(seat.getPrice());

                    SeatDto baseSeatDto = new SeatDto();
                    baseSeatDto.setId(seat.getSeat().getId());
                    baseSeatDto.setSeatNumber(seat.getSeat().getSeatNumber());
                    baseSeatDto.setSeatType(seat.getSeat().getSeatType());
                    baseSeatDto.setBasePrice(seat.getSeat().getBasePrice());
                    seatDto.setSeat(baseSeatDto);
                    return seatDto;
                })
                .collect(Collectors.toList());

        showDto.setAvailableSeats(seatDtos);
        log.trace("Completed mapping show entity to DTO");
        return showDto;
    }
}
