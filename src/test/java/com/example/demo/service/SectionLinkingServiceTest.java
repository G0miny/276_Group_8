package com.example.demo.service;

import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.demo.models.CourseSections;
import com.example.demo.models.SectionSession;
import com.example.demo.Repository.SectionsSessionRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class SectionLinkingServiceTest {

    private final SectionsSessionRepository sessionRepository =
            mock(SectionsSessionRepository.class);

    private final TimeTableConflictService conflictService =
            new TimeTableConflictService();

    private final SectionLinkingService linkingService =
            new SectionLinkingService(
                    conflictService, sessionRepository);

    // Helper method to create course sections
    private CourseSections createSection(
            String section, String code, String associatedClass) {

        return new CourseSections(
                null,
                section,
                code,
                "LEC".equals(code) ? "e" : "n",
                associatedClass,
                null
        );
    }

    // Helper method to create and mock meeting times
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
                "Mon Dec 07 00:00:00 PST 2026"
        );

        when(sessionRepository.findBySection(section))
                .thenReturn(List.of(session));
    }

    @Test
    void testAssociatedSections() {

        CourseSections lecture =
                createSection("D100", "LEC", "1");

        CourseSections tutorial =
                createSection("D101", "TUT", "1");

        CourseSections lab =
                createSection("LA03", "LAB", "1");

        CourseSections unrelatedTutorial =
                createSection("D201", "TUT", "2");

        var result = linkingService.getAssociatedSections(
                lecture,
                List.of(lecture, tutorial, lab, unrelatedTutorial)
        );

        assertEquals(2, result.size());
        assertTrue(result.contains(tutorial));
        assertTrue(result.contains(lab));
        assertFalse(result.contains(unrelatedTutorial));
        assertFalse(result.contains(lecture));
    }

    @Test
    void testLectureOnly() {

        CourseSections lecture =
                createSection("D100", "LEC", "1");

        addSession(lecture, "Mo", "10:00", "11:00");

        var result = linkingService.generateCombinations(
                lecture, List.of(lecture));

        assertEquals(1, result.size());
        assertEquals(List.of(lecture), result.get(0));
    }

    @Test
    void testLectureAndTutorial() {

        CourseSections lecture =
                createSection("D100", "LEC", "1");

        CourseSections tutorial =
                createSection("D101", "TUT", "1");

        addSession(lecture, "Mo", "10:00", "11:00");
        addSession(tutorial, "Tu", "10:00", "11:00");

        var result = linkingService.generateCombinations(
                lecture, List.of(lecture, tutorial));

        assertEquals(1, result.size());
        assertEquals(
                List.of(lecture, tutorial), result.get(0));
    }

    @Test
    void testLectureAndLab() {

        CourseSections lecture =
                createSection("D100", "LEC", "1");

        CourseSections lab =
                createSection("LA03", "LAB", "1");

        addSession(lecture, "Mo", "10:00", "11:00");
        addSession(lab, "Tu", "13:00", "16:00");

        var result = linkingService.generateCombinations(
                lecture, List.of(lecture, lab));

        assertEquals(1, result.size());
        assertEquals(List.of(lecture, lab), result.get(0));
    }

    @Test
    void testLectureTutorialAndLab() {

        CourseSections lecture =
                createSection("D100", "LEC", "1");

        CourseSections tutorial =
                createSection("D101", "TUT", "1");

        CourseSections lab =
                createSection("LA03", "LAB", "1");

        addSession(lecture, "Mo", "10:00", "11:00");
        addSession(tutorial, "We", "08:30", "09:20");
        addSession(lab, "Tu", "13:30", "17:20");

        var result = linkingService.generateCombinations(
                lecture, List.of(lecture, tutorial, lab));

        assertEquals(1, result.size());
        assertEquals(
                List.of(lecture, tutorial, lab), result.get(0));
    }

    @Test
    void testMultipleCombinations() {

        CourseSections lecture =
                createSection("D100", "LEC", "1");

        CourseSections tutorial1 =
                createSection("D101", "TUT", "1");

        CourseSections tutorial2 =
                createSection("D102", "TUT", "1");

        CourseSections lab1 =
                createSection("LA03", "LAB", "1");

        CourseSections lab2 =
                createSection("LA04", "LAB", "1");

        addSession(lecture, "Mo", "10:00", "11:00");
        addSession(tutorial1, "Tu", "09:00", "10:00");
        addSession(tutorial2, "We", "09:00", "10:00");
        addSession(lab1, "Th", "13:00", "16:00");
        addSession(lab2, "Fr", "13:00", "16:00");

        var result = linkingService.generateCombinations(
                lecture,
                List.of(lecture, tutorial1, tutorial2, lab1, lab2)
        );

        assertEquals(4, result.size());
        assertTrue(result.contains(
                List.of(lecture, tutorial1, lab1)));
        assertTrue(result.contains(
                List.of(lecture, tutorial1, lab2)));
        assertTrue(result.contains(
                List.of(lecture, tutorial2, lab1)));
        assertTrue(result.contains(
                List.of(lecture, tutorial2, lab2)));
    }

    @Test
    void testConflictingCombinationRemoved() {

        CourseSections lecture =
                createSection("D100", "LEC", "1");

        CourseSections conflictingTutorial =
                createSection("D101", "TUT", "1");

        CourseSections validTutorial =
                createSection("D102", "TUT", "1");

        addSession(lecture, "Mo", "10:00", "11:00");
        addSession(conflictingTutorial, "Mo", "10:30", "11:30");
        addSession(validTutorial, "Tu", "10:00", "11:00");

        var result = linkingService.generateCombinations(
                lecture,
                List.of(lecture, conflictingTutorial, validTutorial)
        );

        assertEquals(1, result.size());
        assertEquals(
                List.of(lecture, validTutorial), result.get(0));
    }

    @Test
    void testNoValidCombinations() {

        CourseSections lecture =
                createSection("D100", "LEC", "1");

        CourseSections tutorial =
                createSection("D101", "TUT", "1");

        addSession(lecture, "Mo", "10:00", "11:00");
        addSession(tutorial, "Mo", "10:30", "11:30");

        var result = linkingService.generateCombinations(
                lecture, List.of(lecture, tutorial));

        assertTrue(result.isEmpty());
    }
}