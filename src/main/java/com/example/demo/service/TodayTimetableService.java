package com.example.demo.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;

import com.example.demo.models.SectionSession;

@Service
public class TodayTimetableService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern(
            "EEE MMM dd HH:mm:ss z uuuu",
            Locale.ENGLISH);

    public List<SectionSession> getSessionsForDate(
            List<SectionSession> sessions,
            LocalDate date) {

        List<SectionSession> result = new ArrayList<>();

        String day = date.getDayOfWeek()
                .name().substring(0, 2);

        for (SectionSession session : sessions) {

            // Check weekday
            if (!day.equalsIgnoreCase(session.getDay())) {
                continue;
            }

            // Skip sessions with missing dates
            if (session.getStartDate() == null
                    || session.getEndDate() == null) {
                continue;
            }

            LocalDate start = LocalDate.parse(
                    session.getStartDate(), DATE_FORMAT);

            LocalDate end = LocalDate.parse(
                    session.getEndDate(), DATE_FORMAT);

            // Check whether the class is active
            if (!date.isBefore(start)
                    && !date.isAfter(end)) {

                result.add(session);
            }
        }

        // Sort classes chronologically
        result.sort(
                Comparator.comparing(SectionSession::getStartTime));

        return result;
    }
}