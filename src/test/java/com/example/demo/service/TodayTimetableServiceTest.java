package com.example.demo.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.demo.models.SectionSession;

import static org.junit.jupiter.api.Assertions.*;

public class TodayTimetableServiceTest {

    private final TodayTimetableService todayService =
            new TodayTimetableService();

    private final LocalDate testDate =
            LocalDate.of(2026, 11, 30);

    // Helper method to create sessions
    private SectionSession createSession(
            String day,
            String startTime,
            String endTime,
            String startDate,
            String endDate) {

        return new SectionSession(
                null,
                day,
                LocalTime.parse(startTime),
                LocalTime.parse(endTime),
                "Burnaby",
                startDate,
                endDate
        );
    }

    // Test 1: Only return classes on the correct weekday
    @Test
    void testCorrectWeekday() {

        SectionSession monday = createSession(
                "Mo", "10:00", "11:00",
                "Wed Sep 09 00:00:00 PDT 2026",
                "Mon Dec 07 00:00:00 PST 2026"
        );

        SectionSession tuesday = createSession(
                "Tu", "12:00", "13:00",
                "Wed Sep 09 00:00:00 PDT 2026",
                "Mon Dec 07 00:00:00 PST 2026"
        );

        var result = todayService.getSessionsForDate(
                List.of(monday, tuesday), testDate);

        assertEquals(1, result.size());
        assertEquals(monday, result.get(0));
    }

    // Test 2: Exclude sessions outside their active date range
    @Test
    void testOutsideDateRange() {

        SectionSession finished = createSession(
                "Mo", "10:00", "11:00",
                "Wed Sep 09 00:00:00 PDT 2026",
                "Mon Nov 23 00:00:00 PST 2026"
        );

        SectionSession future = createSession(
                "Mo", "12:00", "13:00",
                "Mon Dec 07 00:00:00 PST 2026",
                "Mon Dec 14 00:00:00 PST 2026"
        );

        SectionSession active = createSession(
                "Mo", "14:00", "15:00",
                "Mon Nov 30 00:00:00 PST 2026",
                "Mon Nov 30 00:00:00 PST 2026"
        );

        var result = todayService.getSessionsForDate(
                List.of(finished, future, active), testDate);

        assertEquals(List.of(active), result);
    }

    // Test 3: Return classes in chronological order
    @Test
    void testChronologicalSorting() {

        SectionSession morning = createSession(
                "Mo", "09:00", "10:00",
                "Wed Sep 09 00:00:00 PDT 2026",
                "Mon Dec 07 00:00:00 PST 2026"
        );

        SectionSession afternoon = createSession(
                "Mo", "14:00", "15:00",
                "Wed Sep 09 00:00:00 PDT 2026",
                "Mon Dec 07 00:00:00 PST 2026"
        );

        var result = todayService.getSessionsForDate(
                List.of(afternoon, morning), testDate);

        assertEquals(
                List.of(morning, afternoon), result);
    }

    // Test 4: Skip sessions with missing dates
    @Test
    void testMissingDates() {

        SectionSession missingStart = createSession(
                "Mo", "10:00", "11:00",
                null,
                "Mon Dec 07 00:00:00 PST 2026"
        );

        SectionSession missingEnd = createSession(
                "Mo", "12:00", "13:00",
                "Wed Sep 09 00:00:00 PDT 2026",
                null
        );

        var result = todayService.getSessionsForDate(
                List.of(missingStart, missingEnd), testDate);

        assertTrue(result.isEmpty());
    }
}