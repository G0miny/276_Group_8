package com.example.demo.service;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.example.demo.models.CourseSections;
import com.example.demo.models.SectionSession;
import com.example.demo.Repository.SectionsSessionRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class TimeTableGeneratorServiceTest {

    private final SectionsSessionRepository sessionRepository = mock(SectionsSessionRepository.class);

    private final TimeTableConflictService conflictService = new TimeTableConflictService();

    private final SectionLinkingService linkingService = new SectionLinkingService(
            conflictService, sessionRepository);

    private final TimeTableGeneratorService generatorService = new TimeTableGeneratorService(
            linkingService,
            conflictService,
            sessionRepository);

    // Helper method to create sections
    private CourseSections createSection(
            String section, String code, String associatedClass) {

        return new CourseSections(
                null,
                section,
                code,
                "LEC".equals(code) ? "e" : "n",
                associatedClass,
                null);
    }

    // Helper method to create meeting times
    private void addSession(
            CourseSections section,
            String day, String start, String end) {

        SectionSession session = new SectionSession(
                section,
                day,
                LocalTime.parse(start),
                LocalTime.parse(end),
                "Burnaby",
                "Wed Sep 09 00:00:00 PDT 2026",
                "Mon Dec 07 00:00:00 PST 2026");

        when(sessionRepository.findBySection(section))
                .thenReturn(List.of(session));
    }

    // Test 1: Generate a timetable for one course
    @Test
    void testSingleCourse() {

        CourseSections lecture = createSection("D100", "LEC", "1");

        addSession(lecture, "Mo", "10:00", "11:00");

        var results = generatorService.generateTimetables(
                Map.of("CMPT 276", List.of(lecture)), 10);

        assertEquals(1, results.size());
        assertEquals(1, results.get(0).size());

        assertEquals(
                List.of(lecture),
                results.get(0).get(0).sections());
    }

    // Test 2: Two compatible courses
    @Test
    void testNonConflictingCourses() {

        CourseSections first = createSection("D100", "LEC", "1");

        CourseSections second = createSection("D200", "LEC", "1");

        addSession(first, "Mo", "10:00", "11:00");
        addSession(second, "Tu", "10:00", "11:00");

        var results = generatorService.generateTimetables(
                Map.of(
                        "CMPT 276", List.of(first),
                        "CMPT 365", List.of(second)),
                10);

        assertEquals(1, results.size());
        assertEquals(2, results.get(0).size());
    }

    // Test 3: No possible conflict-free timetable
    @Test
    void testConflictingCourses() {

        CourseSections first = createSection("D100", "LEC", "1");

        CourseSections second = createSection("D200", "LEC", "1");

        addSession(first, "Tu", "13:30", "14:20");
        addSession(second, "Tu", "11:30", "14:20");

        var results = generatorService.generateTimetables(
                Map.of(
                        "CMPT 276", List.of(first),
                        "CMPT 310", List.of(second)),
                10);

        assertTrue(results.isEmpty());
    }

    // Test 4: Forward checking removes conflicting options
    @Test
    void testForwardChecking() {

        CourseSections first = createSection("D100", "LEC", "1");

        CourseSections conflicting = createSection("D100", "LEC", "1");

        CourseSections alternative = createSection("D200", "LEC", "2");

        addSession(first, "Tu", "13:30", "14:20");
        addSession(conflicting, "Tu", "11:30", "14:20");
        addSession(alternative, "We", "11:30", "14:20");

        var results = generatorService.generateTimetables(
                Map.of(
                        "CMPT 276", List.of(first),
                        "CMPT 310",
                        List.of(conflicting, alternative)),
                10);

        assertEquals(1, results.size());

        var sections = results.get(0).stream()
                .flatMap(option -> option.sections().stream())
                .toList();

        assertTrue(sections.contains(first));
        assertTrue(sections.contains(alternative));
        assertFalse(sections.contains(conflicting));
    }

    // Test 5: Generate multiple alternative timetables
    @Test
    void testMultipleTimetables() {

        CourseSections first = createSection("D100", "LEC", "1");

        CourseSections second = createSection("D200", "LEC", "2");

        CourseSections third = createSection("D300", "LEC", "1");

        addSession(first, "Mo", "10:00", "11:00");
        addSession(second, "Tu", "10:00", "11:00");
        addSession(third, "We", "10:00", "11:00");

        var results = generatorService.generateTimetables(
                Map.of(
                        "CMPT 276", List.of(first, second),
                        "CMPT 365", List.of(third)),
                10);

        assertEquals(2, results.size());

        assertTrue(results.stream()
                .allMatch(timetable -> timetable.size() == 2));
    }

    // Test 6: Lecture, tutorial and lab included
    @Test
    void testCompleteCourseCombination() {

        CourseSections lecture = createSection("D100", "LEC", "1");

        CourseSections tutorial = createSection("D101", "TUT", "1");

        CourseSections lab = createSection("LA03", "LAB", "1");

        addSession(lecture, "Mo", "10:30", "11:20");
        addSession(tutorial, "We", "08:30", "09:20");
        addSession(lab, "Tu", "13:30", "17:20");

        var results = generatorService.generateTimetables(
                Map.of(
                        "CHEM 121",
                        List.of(lecture, tutorial, lab)),
                10);

        assertEquals(1, results.size());

        assertEquals(
                List.of(lecture, tutorial, lab),
                results.get(0).get(0).sections());
    }

    // Test 7: Maximum result limit
    @Test
    void testMaximumResults() {

        CourseSections first = createSection("D100", "LEC", "1");

        CourseSections second = createSection("D200", "LEC", "2");

        addSession(first, "Mo", "10:00", "11:00");
        addSession(second, "Tu", "10:00", "11:00");

        var results = generatorService.generateTimetables(
                Map.of("CMPT 276", List.of(first, second)), 1);

        assertEquals(1, results.size());
    }

    // Test 8: Missing meeting times
    @Test
    void testMissingSchedule() {

        CourseSections lecture = createSection("D100", "LEC", "1");

        when(sessionRepository.findBySection(lecture))
                .thenReturn(List.of());

        var results = generatorService.generateTimetables(
                Map.of("CMPT 276", List.of(lecture)), 10);

        assertTrue(results.isEmpty());
    }

    // Test 9: No requested courses
    @Test
    void testEmptyRequest() {

        var results = generatorService.generateTimetables(
                Map.of(), 10);

        assertTrue(results.isEmpty());
    }

    // Test 10: Invalid result limit
    @Test
    void testInvalidResultLimit() {

        CourseSections lecture = createSection("D100", "LEC", "1");

        var results = generatorService.generateTimetables(
                Map.of("CMPT 276", List.of(lecture)), 0);

        assertTrue(results.isEmpty());
    }

    // Test 11: Verify all generated timetables are conflict-free
    @Test
    void testAllResultsAreConflictFree() {

        CourseSections first = createSection("D100", "LEC", "1");

        CourseSections second = createSection("D200", "LEC", "2");

        CourseSections third = createSection("D300", "LEC", "1");

        CourseSections fourth = createSection("D400", "LEC", "2");

        addSession(first, "Mo", "10:00", "11:00");
        addSession(second, "Tu", "10:00", "11:00");
        addSession(third, "Mo", "10:30", "11:30");
        addSession(fourth, "We", "10:00", "11:00");

        var results = generatorService.generateTimetables(
                Map.of(
                        "CMPT 276", List.of(first, second),
                        "CMPT 310", List.of(third, fourth)),
                10);

        assertEquals(3, results.size());

        for (var timetable : results) {

            var sessions = timetable.stream()
                    .flatMap(option -> option.sessions().stream())
                    .toList();

            assertTrue(
                    conflictService.findConflicts(sessions)
                            .isEmpty());
        }
    }
}