package com.example.demo.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

import org.springframework.stereotype.Service;

import com.example.demo.models.CourseSections;
import com.example.demo.models.SectionSession;
import com.example.demo.Repository.SectionsSessionRepository;

@Service
public class TimeTableGeneratorService {

    private final SectionLinkingService linkingService;
    private final TimeTableConflictService conflictService;
    private final SectionsSessionRepository sessionRepository;

    public TimeTableGeneratorService(
            SectionLinkingService linkingService,
            TimeTableConflictService conflictService,
            SectionsSessionRepository sessionRepository) {

        this.linkingService = linkingService;
        this.conflictService = conflictService;
        this.sessionRepository = sessionRepository;
    }

    public record CourseOption(
            List<CourseSections> sections,
            List<SectionSession> sessions) {

    }

    public List<CourseOption> getCourseOptions(
            List<CourseSections> sections) {

        List<CourseOption> options = new ArrayList<>();

        Map<CourseSections, List<SectionSession>> sessionCache = new HashMap<>();

        // Find all lecture sections
        for (CourseSections lecture : sections) {

            if (!"LEC".equalsIgnoreCase(lecture.getSectionCode())) {
                continue;
            }

            // Generate compatible section combinations
            List<List<CourseSections>> combinations = linkingService.generateCombinations(
                    lecture, sections);

            for (List<CourseSections> combination : combinations) {

                List<SectionSession> sessions = new ArrayList<>();
                boolean missingSchedule = false;

                for (CourseSections section : combination) {

                    List<SectionSession> sectionSessions = sessionCache.computeIfAbsent(
                            section,
                            sessionRepository::findBySection);

                    if (sectionSessions.isEmpty()) {
                        missingSchedule = true;
                        break;
                    }

                    sessions.addAll(sectionSessions);
                }

                // Only include options with known meeting times
                if (!missingSchedule) {

                    options.add(
                            new CourseOption(combination, sessions));
                }
            }
        }

        return options;
    }

    private Map<String, List<CourseOption>> forwardCheck(
            CourseOption selectedOption,
            Map<String, List<CourseOption>> remainingCourses) {

        Map<String, List<CourseOption>> filteredCourses = new HashMap<>();

        for (String course : remainingCourses.keySet()) {

            List<CourseOption> validOptions = new ArrayList<>();

            for (CourseOption option : remainingCourses.get(course)) {

                // Check whether the two options conflict
                if (!conflictService.hasSectionConflict(
                        selectedOption.sessions(),
                        option.sessions())) {

                    validOptions.add(option);
                }
            }

            filteredCourses.put(course, validOptions);
        }

        return filteredCourses;
    }

    private String selectNextCourse(
            Map<String, List<CourseOption>> remainingCourses) {

        String selectedCourse = null;
        int minOptions = Integer.MAX_VALUE;

        for (String course : remainingCourses.keySet()) {

            int numberOfOptions = remainingCourses.get(course).size();

            if (numberOfOptions < minOptions) {

                minOptions = numberOfOptions;
                selectedCourse = course;
            }
        }

        return selectedCourse;
    }

    private void backtrack(
            Map<String, List<CourseOption>> remainingCourses,
            List<CourseOption> currentTimetable,
            List<List<CourseOption>> results,
            int maxResults) {

        // Stop when enough timetables have been generated
        if (results.size() >= maxResults) {
            return;
        }

        // Base case: all courses have been selected
        if (remainingCourses.isEmpty()) {

            results.add(new ArrayList<>(currentTimetable));
            return;
        }

        // Select the course with the fewest remaining options
        String selectedCourse = selectNextCourse(remainingCourses);

        List<CourseOption> options = remainingCourses.get(selectedCourse);

        // Copy remaining courses and remove the selected course
        Map<String, List<CourseOption>> nextCourses = new HashMap<>(remainingCourses);

        nextCourses.remove(selectedCourse);

        for (CourseOption option : options) {

            // Forward checking
            Map<String, List<CourseOption>> filteredCourses = forwardCheck(option, nextCourses);

            // Check whether any remaining course has no valid options
            boolean deadEnd = false;

            for (List<CourseOption> remainingOptions : filteredCourses.values()) {

                if (remainingOptions.isEmpty()) {
                    deadEnd = true;
                    break;
                }
            }

            // Skip invalid branches
            if (deadEnd) {
                continue;
            }

            // Add the selected option
            currentTimetable.add(option);

            // Recursively select the next course
            backtrack(
                    filteredCourses,
                    currentTimetable,
                    results,
                    maxResults);

            // Backtrack by removing the last selected option
            currentTimetable.remove(currentTimetable.size() - 1);

            // Stop exploring when the result limit is reached
            if (results.size() >= maxResults) {
                return;
            }
        }
    }

    public List<List<CourseOption>> generateTimetables(
            Map<String, List<CourseSections>> requestedCourses,
            int maxResults) {

        List<List<CourseOption>> results = new ArrayList<>();

        // Validate input
        if (requestedCourses.isEmpty() || maxResults <= 0) {
            return results;
        }

        Map<String, List<CourseOption>> remainingCourses = new HashMap<>();

        // Generate available options for each requested course
        for (String course : requestedCourses.keySet()) {

            List<CourseOption> options = getCourseOptions(requestedCourses.get(course));

            // No complete timetable is possible
            if (options.isEmpty()) {
                return results;
            }

            remainingCourses.put(course, options);
        }

        // Start the recursive search
        backtrack(
                remainingCourses,
                new ArrayList<>(),
                results,
                maxResults);

        return results;
    }

}