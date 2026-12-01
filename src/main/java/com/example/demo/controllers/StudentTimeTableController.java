package com.example.demo.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.example.demo.Repository.CourseRepository;
import com.example.demo.Repository.CourseSectionsRepository;
import com.example.demo.Repository.SectionsSessionRepository;
import com.example.demo.Repository.StudentCourseSelectionRepository;
import com.example.demo.Repository.UserRepository;
import com.example.demo.models.Course;
import com.example.demo.models.CourseSections;
import com.example.demo.models.StudentCourseSelection;
import com.example.demo.models.User;
import com.example.demo.service.CourseSyncService;
import com.example.demo.service.TimeTableGeneratorService;
import com.example.demo.service.TimeTableGeneratorService.CourseOption;
import com.example.demo.service.TodayTimetableService;

import jakarta.servlet.http.HttpSession;

import java.util.List;
import java.util.Locale;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

import com.example.demo.service.TimeTableConflictService;
import com.example.demo.models.SectionSession;

@RestController
@RequestMapping("/api/my-timetable")
public class StudentTimeTableController {

    private final CourseSyncService courseSyncService;
    private final CourseRepository courseRepository;
    private final CourseSectionsRepository courseSectionsRepository;
    private final SectionsSessionRepository sessionRepository;
    private final StudentCourseSelectionRepository selectionRepository;
    private final UserRepository userRepository;
    private final TimeTableConflictService conflictService;
    private final TimeTableGeneratorService generatorService;
    private final TodayTimetableService todayService;

    public StudentTimeTableController(
            CourseSyncService courseSyncService,
            CourseRepository courseRepository,
            CourseSectionsRepository courseSectionsRepository,
            SectionsSessionRepository sessionRepository,
            StudentCourseSelectionRepository selectionRepository,
            UserRepository userRepository,
            TimeTableConflictService conflictService,
            TimeTableGeneratorService generatorService,
            TodayTimetableService todayService) {

        this.courseSyncService = courseSyncService;
        this.courseRepository = courseRepository;
        this.courseSectionsRepository = courseSectionsRepository;
        this.sessionRepository = sessionRepository;
        this.selectionRepository = selectionRepository;
        this.userRepository = userRepository;
        this.conflictService = conflictService;
        this.generatorService = generatorService;
        this.todayService = todayService;
    }

    // meeting information returned
    public record MeetingView(
            Long id,
            String day,
            String startTime,
            String endTime,
            String campus,
            String startDate,
            String endDate) {
    }

    // Saved course information retruned
    public record SelectionView(
            Long id,
            int year,
            String term,
            String department,
            String course,
            String title,
            String section,
            String sectionCode,
            List<MeetingView> meetings

    ) {
    }

    // Data recived when a student selects a course section
    public record SelectionRequest(
            int year,
            String term,
            String department,
            String course,
            String section) {
    }

    public record RequestedCourse(
            String department,
            String course) {
    }

    public record GenerationRequest(
            int year,
            String term,
            List<RequestedCourse> courses,
            int maxResults) {
    }

    public record ConflictSessionView(
            Long id,
            String department,
            String course,
            String section,
            String day,
            String startTime,
            String endTime) {
    }

    public record ConflictView(
            ConflictSessionView first,
            ConflictSessionView second) {
    }

    public record GeneratedSectionView(
            int year,
            String term,
            String department,
            String course,
            String title,
            String section,
            String sectionCode,
            List<MeetingView> meetings) {
    }

    public record TodayView(
            String date,
            List<GeneratedSectionView> classes,
            String lastClassEnd) {
    }

    private User getLoggedInUser(HttpSession session) {

        // Retrive user from login
        Object loggedIn = session.getAttribute("loggedInUser");

        // Check if the student is still logged in
        if (!(loggedIn instanceof User user) || user.getUid() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in");
        }

        return userRepository.findById(user.getUid())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "user not found"));
    }

    private SelectionView toView(StudentCourseSelection selection) {

        CourseSections section = selection.getSection();
        Course course = section.getCourse();

        // Find the lecture times for a section
        List<MeetingView> meetings = sessionRepository
                .findBySection(section)
                .stream()
                .map(meeting -> new MeetingView(
                        meeting.getId(),
                        meeting.getDay(),
                        meeting.getStartTime().toString(),
                        meeting.getEndTime().toString(),
                        meeting.getCampus(),
                        meeting.getStartDate(),
                        meeting.getEndDate()))
                .toList();

        // Return course information
        return new SelectionView(
                selection.getId(),
                course.getYear(),
                course.getTerm(),
                course.getDepartment(),
                course.getCourseNumber(),
                course.getTitle(),
                section.getSection(),
                section.getSectionCode(),
                meetings);
    }

    private List<SectionSession> getStudentSessions(User user) {

        List<StudentCourseSelection> selections = selectionRepository.findByUser_Uid(user.getUid());

        List<SectionSession> sessions = new ArrayList<>();

        // Retrive all sessions from the selected sections
        for (StudentCourseSelection selection : selections) {
            sessions.addAll(sessionRepository.findBySection(selection.getSection()));
        }
        return sessions;
    }

    private ConflictSessionView toConflictSessionView(SectionSession session) {

        CourseSections section = session.getSection();
        Course course = section.getCourse();

        return new ConflictSessionView(
                session.getId(),
                course.getDepartment(),
                course.getCourseNumber(),
                section.getSection(),
                session.getDay(),
                session.getStartTime().toString(),
                session.getEndTime().toString());
    }

    @GetMapping
    public List<SelectionView> getMyTimetable(HttpSession session) {

        User user = getLoggedInUser(session);

        return selectionRepository.findByUser_Uid(user.getUid()).stream().map(this::toView).toList();
    }

    @GetMapping("/conflicts")
    public List<ConflictView> getConflicts(HttpSession session) {

        // Retrive the logged in user
        User user = getLoggedInUser(session);

        // Retrive all selected class sessions
        List<SectionSession> sessions = getStudentSessions(user);

        // Detect timetable conflicts
        return conflictService.findConflicts(sessions)
                .stream()
                .map(conflict -> new ConflictView(
                        toConflictSessionView(conflict.first()),
                        toConflictSessionView(conflict.second())))
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SelectionView addSection(
            @RequestBody SelectionRequest request,
            HttpSession session) {

        // Get the logged-in student
        User user = getLoggedInUser(session);

        // Check that the request contains valid information
        if (request == null ||
                request.year() < 2000 ||
                request.term() == null ||
                request.department() == null ||
                request.course() == null ||
                request.section() == null ||
                request.term().isBlank() ||
                request.department().isBlank() ||
                request.course().isBlank() ||
                request.section().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid course selection");
        }

        // Format the information
        int year = request.year();

        String term = request.term().trim().toLowerCase(Locale.ROOT);
        String department = request.department().trim().toLowerCase(Locale.ROOT);
        String courseNumber = request.course().trim().toUpperCase(Locale.ROOT);
        String sectionName = request.section().trim().toUpperCase(Locale.ROOT);

        // Fetch and save course information
        courseSyncService.syncCourse(
                year, term, department, courseNumber);

        // Find the saved course in our database
        Course course = courseRepository
                .findByYearAndTermAndDepartmentAndCourseNumber(
                        year, term, department, courseNumber)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Course not found"));

        // Find the section the student selected
        CourseSections section = courseSectionsRepository
                .findByCourseAndSection(course, sectionName)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Section not found"));

        // Prevent the student from adding the same section twice
        if (selectionRepository.existsByUser_UidAndSection_Id(
                user.getUid(), section.getId())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Section already selected");
        }

        // Prevent selecting two lecture sections for the same course
        if ("LEC".equalsIgnoreCase(section.getSectionCode())) {

            List<StudentCourseSelection> savedSelections = selectionRepository.findByUser_Uid(user.getUid());

            for (StudentCourseSelection saved : savedSelections) {

                CourseSections savedSection = saved.getSection();

                boolean sameCourse = savedSection.getCourse().getId()
                        .equals(course.getId());

                boolean isLecture = "LEC".equalsIgnoreCase(savedSection.getSectionCode());

                if (sameCourse && isLecture) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "You already selected a lecture for this course");
                }
            }
        }

        // Save the student's selection
        StudentCourseSelection selection = new StudentCourseSelection(user, section);

        selection = selectionRepository.save(selection);

        // Return the saved section and its class times
        return toView(selection);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeSection(
            @PathVariable Long id,
            HttpSession session) {

        // Get the logged-in student
        User user = getLoggedInUser(session);

        // Find the saved selection
        StudentCourseSelection selection = selectionRepository
                .findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Selection not found"));

        // Make sure the selection belongs to this student
        if (!selection.getUser().getUid().equals(user.getUid())) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Selection not found");
        }

        // Delete only the student's selection
        selectionRepository.delete(selection);

    }

    @PostMapping("/generate")
    public List<List<GeneratedSectionView>> generateTimetables(
            @RequestBody GenerationRequest request,
            HttpSession session) {

        getLoggedInUser(session);

        // Validate request
        if (request.courses() == null
                || request.courses() == null
                || request.courses().isEmpty()
                || request.term() == null
                || request.term().isBlank()
                || request.year() < 2000
                || request.maxResults() <= 0
                || request.maxResults() > 20) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid generation request");
        }

        Map<String, List<CourseSections>> requestedCourses = new HashMap<>();

        int year = request.year();
        String term = request.term().trim().toLowerCase(Locale.ROOT);

        // Retrieve all sections for each requested course
        for (RequestedCourse requested : request.courses()) {

            if (requested == null
                    || requested.department() == null
                    || requested.department().isBlank()
                    || requested.course() == null
                    || requested.course().isBlank()) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid course");
            }

            String department = requested.department().trim().toLowerCase(Locale.ROOT);

            String courseNumber = requested.course().trim().toUpperCase(Locale.ROOT);

            String key = department + "-" + courseNumber;

            // Avoid synchronizing duplicate courses
            if (requestedCourses.containsKey(key)) {
                continue;
            }

            courseSyncService.syncCourse(
                    year, term, department, courseNumber);

            Course course = courseRepository
                    .findByYearAndTermAndDepartmentAndCourseNumber(
                            year, term, department, courseNumber)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Course not found"));

            List<CourseSections> sections = courseSectionsRepository.findByCourse(course);

            requestedCourses.put(key, sections);
        }

        // Generate conflict-free timetables
        List<List<CourseOption>> timetables = generatorService.generateTimetables(
                requestedCourses,
                request.maxResults());

        // Convert results to response objects
        return timetables.stream()
                .map(timetable -> timetable.stream()
                        .flatMap(option -> option.sections().stream()
                                .map(section -> toGeneratedSectionView(
                                        section, option.sessions())))
                        .toList())
                .toList();
    }

    private GeneratedSectionView toGeneratedSectionView(
            CourseSections section,
            List<SectionSession> sessions) {

        Course course = section.getCourse();

        List<MeetingView> meetings = sessions.stream()
                .filter(meeting -> meeting.getSection().getId()
                        .equals(section.getId()))
                .map(meeting -> new MeetingView(
                        meeting.getId(),
                        meeting.getDay(),
                        meeting.getStartTime().toString(),
                        meeting.getEndTime().toString(),
                        meeting.getCampus(),
                        meeting.getStartDate(),
                        meeting.getEndDate()))
                .toList();

        return new GeneratedSectionView(
                course.getYear(),
                course.getTerm(),
                course.getDepartment(),
                course.getCourseNumber(),
                course.getTitle(),
                section.getSection(),
                section.getSectionCode(),
                meetings);
    }

    @GetMapping("/today")
    public TodayView getTodayTimetable(HttpSession session) {

        User user = getLoggedInUser(session);

        LocalDate today = LocalDate.now(
                ZoneId.of("America/Vancouver"));

        List<SectionSession> sessions = getStudentSessions(user);

        List<SectionSession> todaySessions = todayService.getSessionsForDate(
                sessions, today);

        List<GeneratedSectionView> classes = todaySessions.stream()
                .map(SectionSession::getSection)
                .distinct()
                .map(section -> toGeneratedSectionView(
                        section, todaySessions))
                .toList();

        String lastClassEnd = todaySessions.stream()
                .map(SectionSession::getEndTime)
                .max(Comparator.naturalOrder())
                .map(Object::toString)
                .orElse(null);

        return new TodayView(
                today.toString(),
                classes,
                lastClassEnd);
    }
}
