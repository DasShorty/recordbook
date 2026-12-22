package de.dasshorty.recordbook.book.week;

import de.dasshorty.recordbook.authentication.AuthenticationService;
import de.dasshorty.recordbook.book.Book;
import de.dasshorty.recordbook.book.BookRepository;
import de.dasshorty.recordbook.book.BookService;
import de.dasshorty.recordbook.book.week.day.BookDay;
import de.dasshorty.recordbook.book.week.day.BookDayRepository;
import de.dasshorty.recordbook.book.week.day.dto.UpdateBookDayCommand;
import de.dasshorty.recordbook.book.week.day.exceptions.BookDayNotFoundException;
import de.dasshorty.recordbook.book.week.dto.BookWeekDto;
import de.dasshorty.recordbook.book.week.dto.UpdateBookWeekCommand;
import de.dasshorty.recordbook.book.week.exceptions.BookWeekNotFoundException;
import de.dasshorty.recordbook.book.week.exceptions.BookWeekNotLockedException;
import de.dasshorty.recordbook.mail.MailService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoField;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class BookWeekService {

    private final BookRepository bookRepository;
    private final BookWeekRepository bookWeekRepository;
    private final BookDayRepository bookDayRepository;
    private final BookService bookService;
    private final AuthenticationService authenticationService;
    private final MailService mailService;

    public BookWeekService(BookRepository bookRepository, BookWeekRepository bookWeekRepository, BookDayRepository bookDayRepository, BookService bookService, AuthenticationService authenticationService, MailService mailService) {
        this.bookRepository = bookRepository;
        this.bookWeekRepository = bookWeekRepository;
        this.bookDayRepository = bookDayRepository;
        this.bookService = bookService;
        this.authenticationService = authenticationService;
        this.mailService = mailService;
    }

    @Transactional
    public Optional<BookWeekDto> getOrCreateWeekForBook(Book book, int calendarWeek, int year) {

        var existing = findExistingWeek(calendarWeek, year, book.getId());
        if (existing.isPresent()) {
            return existing;
        }

        BookWeek newWeek = createAndAttachWeek(book, calendarWeek, year);

        return Optional.of(newWeek.toDto());
    }

    private Book findBookOf(BookWeek week) {
        Book book = this.bookRepository.findBookByWeekId(week.getId()).orElseThrow(() -> new BookWeekNotFoundException("Das Buch zur Woche konnte nicht gefunden werden"));
        this.bookService.assertAccess(book);
        return book;
    }

    @Transactional
    public void deleteWeek(BookWeek week) {
        Book weekBook = this.findBookOf(week);

        if (week.isLocked()) {
            throw new IllegalStateException("Die Woche ist gesperrt und kann nicht gelöscht werden!");
        }

        if (week.getSignedFromTrainer() != null) {
            throw new IllegalStateException("Die Woche ist bereits von einem Ausbilder unterschrieben und kann nicht gelöscht werden!");
        }

        List<BookWeek> weeks = weekBook.getWeeks();
        weeks.remove(week);
        weekBook.setWeeks(weeks);
        this.bookService.updateBookEntity(weekBook);
        this.bookWeekRepository.delete(week);
    }

    private Optional<BookWeekDto> findExistingWeek(int calendarWeek, int year, UUID bookId) {
        return this.bookWeekRepository.findByCalendarWeekAndBookId(calendarWeek, year, bookId).map(BookWeek::toDto);
    }

    private BookWeek createAndAttachWeek(Book book, int calendarWeek, int year) {
        BookWeek newWeek = BookWeek.createEmptyWeek(calendarWeek, year, this.createBookDays(calendarWeek, year));
        newWeek = this.bookWeekRepository.save(newWeek);

        var bookWeeks = new ArrayList<>(book.getWeeks());
        bookWeeks.add(newWeek);
        book.setWeeks(bookWeeks);

        this.bookService.updateBookEntity(book);

        return newWeek;
    }

    private List<BookDay> createBookDays(int calendarWeek, int year) {
        List<BookDay> bookDays = new ArrayList<>();

        LocalDate dayOfWeek = this.getMondayOfWeek(calendarWeek, year);

        for (int i = 0; i < 7; i++) {
            bookDays.add(this.createBookDay(dayOfWeek.getDayOfMonth(), dayOfWeek.getMonthValue(), dayOfWeek.getYear()));
            dayOfWeek = dayOfWeek.plusDays(1);
        }

        return this.bookDayRepository.saveAll(bookDays);
    }

    private LocalDate getMondayOfWeek(int calendarWeek, int year) {
        return LocalDate.of(year, 1, 4).with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, calendarWeek).with(ChronoField.DAY_OF_WEEK, DayOfWeek.MONDAY.getValue());
    }


    private BookDay createBookDay(int day, int month, int year) {
        return new BookDay(LocalDate.of(year, month, day));
    }

    @Transactional
    public Optional<BookWeekDto> updateWeek(UUID bookId, final BookWeek week, UpdateBookWeekCommand updateDto) {

        // Verify the week belongs to the specified book by checking if it exists in the book's weeks
        boolean weekBelongsToBook = this.bookWeekRepository.findByCalendarWeekAndBookId(week.getCalendarWeek(), week.getYear(), bookId)
                .map(w -> w.getId().equals(week.getId())).orElse(false);

        if (!weekBelongsToBook) {
            throw new BookWeekNotFoundException("week does not belong to the specified book");
        }

        if (week.isLocked()) {
            throw new IllegalStateException("Die Woche ist gesperrt und kann nicht bearbeitet werden!");
        }

        // Update each day
        for (UpdateBookDayCommand dayDto : updateDto.days()) {
            BookDay day = week.getDays().stream().filter(d -> d.getId().equals(dayDto.id())).findFirst().orElseThrow(() -> new BookDayNotFoundException("day not found"));

            day.setHours(dayDto.hours());
            day.setMinutes(dayDto.minutes());
            day.setPresence(dayDto.presence());
            day.setPresenceLocation(dayDto.presenceLocation());
            this.bookDayRepository.save(day);
        }

        // Save the updated week
        week.setText(WeekNotes.sanitize(updateDto.text()));
        return Optional.of(this.bookWeekRepository.save(week).toDto());
    }

    @Transactional
    public BookWeekDto submitWeek(BookWeek week) {
        var book = this.findBookOf(week);

        if (week.getSignedFromTrainer() != null) {
            throw new IllegalStateException("week is already signed from the trainer");
        }

        if (week.isLocked()) {
            throw new IllegalStateException("week is already locked");
        }

        week.setLocked(true);
        week = this.bookWeekRepository.save(week);

        this.mailService.sendNewApprovalRequired(week, book.getTrainer().toDto(), book.getTrainee().toDto());

        return week.toDto();
    }

    @Transactional
    public BookWeekDto acceptWeek(BookWeek week, String trainerAccessToken) {

        var book = this.findBookOf(week);

        var user = this.authenticationService.obtainUserByToken(trainerAccessToken).orElseThrow(() -> new IllegalStateException("user token is not existing"));

        if (week.getSignedFromTrainer() != null) {
            throw new IllegalStateException("week is already signed from the trainer");
        }

        if (!week.isLocked()) {
            throw new BookWeekNotLockedException("Week " + week.getCalendarWeek() + " of year " + week.getYear() + " is not locked and cannot be accepted.");
        }

        week.setSignedFromTrainer(user);

        BookWeek bookWeek = this.bookWeekRepository.save(week);

        this.mailService.sendWeekApproved(bookWeek, book.getTrainer().toDto(), book.getTrainee().toDto());

        return bookWeek.toDto();
    }

    @Transactional
    public BookWeekDto denyWeek(BookWeek week) {

        var book = this.findBookOf(week);

        if (week.getSignedFromTrainer() != null) {
            throw new IllegalStateException("week is already signed from the trainer");
        }

        if (!week.isLocked()) {
            throw new BookWeekNotLockedException("Week " + week.getCalendarWeek() + " of year " + week.getYear() + " is not locked and cannot be denied.");
        }

        week.setSignedFromTrainer(null);
        week.setLocked(false);

        BookWeek bookWeek = this.bookWeekRepository.save(week);

        this.mailService.sendWeekDenied(bookWeek, book.getTrainer().toDto(), book.getTrainee().toDto());

        return bookWeek.toDto();
    }
}
