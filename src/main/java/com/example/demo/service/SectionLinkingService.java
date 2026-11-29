package com.example.demo.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.example.demo.models.CourseSections;
import com.example.demo.models.SectionSession;
import com.example.demo.Repository.SectionsSessionRepository;

@Service
public class SectionLinkingService {

    private final TimeTableConflictService conflictService;
    private final SectionsSessionRepository sessionRepository;

    public SectionLinkingService(
            TimeTableConflictService conflictService,
            SectionsSessionRepository sessionRepository) {

        this.conflictService = conflictService;
        this.sessionRepository = sessionRepository;
    }

    // Find tutorials and labs associated with a lecture
    public List<CourseSections> getAssociatedSections(
            CourseSections lecture,
            List<CourseSections> sections) {

        List<CourseSections> associatedSections = new ArrayList<>();

        for (CourseSections section : sections) {

            // Only consider tutorials and labs
            if (!"TUT".equalsIgnoreCase(section.getSectionCode())
                    && !"LAB".equalsIgnoreCase(section.getSectionCode())) {
                continue;
            }

            // Check whether sections belong to the same group
            if (lecture.getAssociatedClass() != null
                    && Objects.equals(lecture.getAssociatedClass(),
                                      section.getAssociatedClass())) {

                associatedSections.add(section);
            }
        }

        return associatedSections;
    }

    // Generate valid course combinations
    public List<List<CourseSections>> generateCombinations(
            CourseSections lecture,
            List<CourseSections> sections) {

        List<List<CourseSections>> combinations = new ArrayList<>();

        List<CourseSections> associatedSections =
                getAssociatedSections(lecture, sections);

        List<CourseSections> tutorials = new ArrayList<>();
        List<CourseSections> labs = new ArrayList<>();

        // Separate tutorials and labs
        for (CourseSections section : associatedSections) {

            if ("TUT".equalsIgnoreCase(section.getSectionCode())) {
                tutorials.add(section);
            }

            if ("LAB".equalsIgnoreCase(section.getSectionCode())) {
                labs.add(section);
            }
        }

        // Case 1: Lecture only
        if (tutorials.isEmpty() && labs.isEmpty()) {

            combinations.add(List.of(lecture));
        }

        // Case 2: Lecture and tutorial
        else if (labs.isEmpty()) {

            for (CourseSections tutorial : tutorials) {

                combinations.add(List.of(lecture, tutorial));
            }
        }

        // Case 3: Lecture and lab
        else if (tutorials.isEmpty()) {

            for (CourseSections lab : labs) {

                combinations.add(List.of(lecture, lab));
            }
        }

        // Case 4: Lecture, tutorial and lab
        else {

            for (CourseSections tutorial : tutorials) {

                for (CourseSections lab : labs) {

                    combinations.add(List.of(lecture, tutorial, lab));
                }
            }
        }

        // Remove combinations with internal timetable conflicts
        combinations.removeIf(combination ->
                hasInternalConflict(combination));

        return combinations;
    }

    // Check for conflicts within a course combination
    public boolean hasInternalConflict(
            List<CourseSections> combination) {

        List<SectionSession> sessions = new ArrayList<>();

        // Retrieve all sessions belonging to each section
        for (CourseSections section : combination) {

            sessions.addAll(
                sessionRepository.findBySection(section)
            );
        }

        // Check for overlapping sessions
        return !conflictService.findConflicts(sessions).isEmpty();
    }
}