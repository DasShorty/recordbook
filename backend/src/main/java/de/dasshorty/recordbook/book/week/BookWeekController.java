package de.dasshorty.recordbook.book.week;

import de.dasshorty.recordbook.book.Book;
import de.dasshorty.recordbook.book.BookService;
import de.dasshorty.recordbook.book.week.dto.BookWeekDto;
import de.dasshorty.recordbook.book.week.dto.UpdateBookWeekCommand;
import de.dasshorty.recordbook.http.result.ErrorResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.temporal.IsoFields;

@RestController
@RequestMapping("/books")
public class BookWeekController {

    private final BookService bookService;
    private final BookWeekService bookWeekService;

    public BookWeekController(BookService bookService, BookWeekService bookWeekService) {
        this.bookService = bookService;
        this.bookWeekService = bookWeekService;
    }

    @GetMapping("/{bookId}/weeks")
    @PreAuthorize("hasAnyAuthority('ADMINISTRATOR', 'TRAINER', 'TRAINEE')")
    public ResponseEntity<Page<BookWeekDto>> getWeeks(@PathVariable("bookId") Book book, @PageableDefault Pageable pageable) {
        this.bookService.assertAccess(book);
        return ResponseEntity.ok(bookService.getBookWeeks(book.getId(), pageable).map(BookWeek::toDto));
    }

    @GetMapping("/{bookId}/weeks/{year}/{cw}")
    @PreAuthorize("hasAnyAuthority('ADMINISTRATOR', 'TRAINER', 'TRAINEE')")
    public ResponseEntity<?> getWeekByCalendarWeek(@PathVariable("bookId") Book book, @PathVariable("cw") @Min(1) Integer calendarWeek, @PathVariable Integer year) {
        this.bookService.assertAccess(book);

        if (year < 1970 || year > 2200) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorResult("invalid year", "year"));
        }

        // 28 December always lies in the last ISO week of its year
        int weeksInYear = LocalDate.of(year, 12, 28).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);

        if (calendarWeek < 1 || calendarWeek > weeksInYear) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorResult("invalid calendar week", "week"));
        }

        var week = this.bookWeekService.getOrCreateWeekForBook(book, calendarWeek, year);
        return ResponseEntity.of(week);
    }

    @PutMapping("/{bookId}/weeks/{weekId}")
    @PreAuthorize("hasAnyAuthority('TRAINEE')")
    public ResponseEntity<?> updateWeek(@PathVariable("bookId") Book book, @PathVariable("weekId") BookWeek bookWeek, @Valid @RequestBody UpdateBookWeekCommand updateDto) {
        this.bookService.assertAccess(book);
        var updatedWeek = this.bookWeekService.updateWeek(book.getId(), bookWeek, updateDto);
        return ResponseEntity.of(updatedWeek);
    }

    @PatchMapping("/weeks/{weekId}/submit")
    @PreAuthorize("hasAnyAuthority('TRAINEE')")
    public ResponseEntity<?> submitWeek(@PathVariable("weekId") BookWeek bookWeek) {
        return ResponseEntity.ok(this.bookWeekService.submitWeek(bookWeek));
    }

    @PatchMapping("/weeks/{weekId}/accept")
    @PreAuthorize("hasAnyAuthority('TRAINER', 'ADMINISTRATOR')")
    public ResponseEntity<?> acceptWeek(@PathVariable("weekId") BookWeek bookWeek, @CookieValue("access_token") String accessToken) {
        return ResponseEntity.ok(this.bookWeekService.acceptWeek(bookWeek, accessToken));
    }

    @PatchMapping("/weeks/{weekId}/deny")
    @PreAuthorize("hasAnyAuthority('TRAINER', 'ADMINISTRATOR')")
    public ResponseEntity<?> denyWeek(@PathVariable("weekId") BookWeek bookWeek) {
        return ResponseEntity.ok(this.bookWeekService.denyWeek(bookWeek));
    }

    @DeleteMapping("/weeks/{weekId}")
    @PreAuthorize("hasAnyAuthority('TRAINEE', 'ADMINISTRATOR')")
    public ResponseEntity<?> deleteWeek(@PathVariable("weekId") BookWeek bookWeek) {
        this.bookWeekService.deleteWeek(bookWeek);
        return ResponseEntity.noContent().build();
    }
}
