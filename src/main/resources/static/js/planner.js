const courseForm = document.getElementById("courseForm");
const courseResults = document.getElementById("courseResults");
const searchStatus = document.getElementById("searchStatus");

const savedCourses = document.getElementById("savedCourses");
const savedStatus = document.getElementById("savedStatus");
const weeklyTimetable = document.getElementById("weeklyTimetable");
const conflictWarnings = document.getElementById("conflictWarnings");

const clearSearch = document.getElementById("clearSearch");

const generatorForm = document.getElementById("generatorForm");
const generatorCourses = document.getElementById("generatorCourses");
const addGeneratorCourse = document.getElementById("addGeneratorCourse");
const generatorStatus = document.getElementById("generatorStatus");
const generatedTimetables = document.getElementById("generatedTimetables");

const todayDate = document.getElementById("todayDate");
const todayClasses = document.getElementById("todayClasses");
const lastClassEnd = document.getElementById("lastClassEnd");

let searchVersion = 0;

clearSearch.addEventListener("click", function() {

    searchVersion++;

    document.getElementById("department").value = "";
    document.getElementById("course").value = "";

    courseResults.replaceChildren();
    searchStatus.textContent = "";

    document.getElementById("department").focus();
});


// Search for courses
courseForm.addEventListener("submit", async function (event) {

    event.preventDefault();

    const currentSearch = ++searchVersion;

    const year = document.getElementById("year").value;
    const term = document.getElementById("term").value;
    const department = document.getElementById("department").value.trim();
    const course = document.getElementById("course").value.trim();

    courseResults.replaceChildren();

    if (!year || !term || !department || !course) {
        searchStatus.textContent = "Please complete all fields.";
        return;
    }

    const params = new URLSearchParams({
        year: year,
        term: term,
        department: department.toLowerCase(),
        course: course
    });

    searchStatus.textContent = "Searching...";

    try {
        const response = await fetch("/api/courses?" + params);

        if (!response.ok) {
            throw new Error("Could not find courses");
        }

        const sections = await response.json();

        if (currentSearch !== searchVersion) {
            return;
        }

        if (!Array.isArray(sections) || sections.length === 0) {
            searchStatus.textContent = "No courses found.";
            return;
        }

        searchStatus.textContent = sections.length + " sections found";

        for (const section of sections) {

            const card = document.createElement("div");
            card.className = "course-card";

            const title = document.createElement("h3");
            title.textContent =
                department.toUpperCase() + " " +
                course + " - " + (section.title ?? "Title unavailable");

            const info = document.createElement("p");
            info.textContent =
                "Section: " + (section.text ?? "Unavailable") +
                " | Type: " + (section.sectionCode ?? "Unavailable") +
                " | Associated Class: " + (section.associatedClass ?? "Unavailable");

            card.append(title, info);

            // View schedule button
            if (section.classType === "e" || section.classType === "n") {

                const viewButton = document.createElement("button");
                viewButton.textContent = "View Schedule";

                const scheduleInfo = document.createElement("div");
                scheduleInfo.hidden = true;

                viewButton.addEventListener("click", async function () {

                    scheduleInfo.hidden = false;
                    scheduleInfo.textContent = "Loading schedule...";

                    const detailParams = new URLSearchParams(params);
                    detailParams.set("section", section.value);

                    try {
                        const response = await fetch(
                            "/api/courses/details?" + detailParams
                        );

                        if (!response.ok) {
                            throw new Error("Could not load schedule");
                        }

                        const detail = await response.json();
                        const meetings = detail?.courseSchedule || [];

                        scheduleInfo.replaceChildren();

                        if (meetings.length === 0) {
                            scheduleInfo.textContent = "No schedule available";
                        }

                        for (const meeting of meetings) {
                            const p = document.createElement("p");

                            p.textContent =
                                meeting.days + " " +
                                meeting.startTime + " - " +
                                meeting.endTime + " (" +
                                meeting.campus + ")";

                            scheduleInfo.appendChild(p);
                        }

                    } catch (error) {
                        scheduleInfo.textContent = error.message;
                    }
                });

                card.append(viewButton, scheduleInfo);
            }

            // Add to timetable button
            const addButton = document.createElement("button");
            addButton.textContent = "Add to Timetable";

            const message = document.createElement("p");

            addButton.addEventListener("click", async function () {

                addButton.disabled = true;
                message.textContent = "Adding...";

                const selection = {
                    year: Number(year),
                    term: term,
                    department: department.toLowerCase(),
                    course: course,
                    section: section.value
                };

                try {
                    const response = await fetch("/api/my-timetable", {
                        method: "POST",
                        headers: {
                            "Content-Type": "application/json"
                        },
                        body: JSON.stringify(selection)
                    });

                    if (response.status === 409) {
                        addButton.textContent = "Already Added";
                        message.textContent = "Section already selected";
                        return;
                    }

                    if (response.status === 401) {
                        throw new Error("Please log in first");
                    }

                    if (!response.ok) {
                        throw new Error("Could not add section");
                    }

                    addButton.textContent = "Added";
                    message.textContent = "Section added successfully";

                    await loadSavedCourses();

                } catch (error) {
                    message.textContent = error.message;
                    addButton.disabled = false;
                }
            });

            card.append(addButton, message);
            courseResults.appendChild(card);
        }

    } catch (error) {

        if (currentSearch === searchVersion) {
            searchStatus.textContent = error.message;
        }
    }
});

// Add another requested course
addGeneratorCourse.addEventListener("click", function () {

    const row = document.createElement("div");
    row.className = "generator-course";

    const department = document.createElement("input");
    department.className = "generator-department";
    department.placeholder = "Department e.g. CMPT";
    department.required = true;

    const course = document.createElement("input");
    course.className = "generator-number";
    course.placeholder = "Course e.g. 276";
    course.required = true;

    const removeButton = document.createElement("button");
    removeButton.type = "button";
    removeButton.textContent = "Remove";

    removeButton.addEventListener("click", function () {
        row.remove();
    });

    row.append(department, course, removeButton);
    generatorCourses.appendChild(row);
});

// Load saved courses from database
async function loadSavedCourses() {

    savedCourses.replaceChildren();
    conflictWarnings.replaceChildren();
    savedStatus.textContent = "Loading saved courses...";

    try {
        const response = await fetch("/api/my-timetable");

        if (!response.ok) {
            throw new Error("Could not load saved courses");
        }

        const selections = await response.json();

        savedStatus.textContent = selections.length + " saved sections";

        for (const selection of selections) {

            const card = document.createElement("div");
            card.className = "course-card";

            const title = document.createElement("h3");
            title.textContent =
                selection.department.toUpperCase() + " " +
                selection.course + " - " +
                selection.title;

            const info = document.createElement("p");
            info.textContent = "Section: " + selection.section;

            card.append(title, info);

            // Display class times
            for (const meeting of selection.meetings) {

                const p = document.createElement("p");

                p.textContent =
                    meeting.day + " " +
                    meeting.startTime + " - " +
                    meeting.endTime;

                card.appendChild(p);
            }

            // Remove button
            const removeButton = document.createElement("button");
            removeButton.textContent = "Remove";

            removeButton.addEventListener("click", async function () {

                removeButton.disabled = true;

                try {
                    const response = await fetch(
                        "/api/my-timetable/" + selection.id,
                        { method: "DELETE" }
                    );

                    if (!response.ok) {
                        throw new Error("Could not remove section");
                    }

                    await loadSavedCourses();

                } catch (error) {
                    savedStatus.textContent = error.message;
                    removeButton.disabled = false;
                }
            });

            card.appendChild(removeButton);
            savedCourses.appendChild(card);
        }

        // Retrive and display timetable conflicts 
        let conflicts = [];

        try {
            conflicts = await loadConflicts();
            showConflictWarnings(conflicts);

        } catch (error) {
            conflictWarnings.textContent = error.message;
        }

        // Update the weekly timetable
        showWeeklyTimetable(selections, conflicts);
        await loadTodayTimetable();

    } catch (error) {
        savedStatus.textContent = error.message;
        weeklyTimetable.replaceChildren();
    }
}

// Retrive timetable conflicts
async function loadConflicts() {

    const response = await fetch("/api/my-timetable/conflicts");

    if (!response.ok) {
        throw new Error("Could not load timetable conflicts");
    }

    const conflicts = await response.json();

    return conflicts;

}

function showConflictWarnings(conflicts) {

    // Remove previous message 
    conflictWarnings.replaceChildren();

    // Display each detected conflict 
    for (const conflict of conflicts) {

        const first = conflict.first;
        const second = conflict.second;

        const warning = document.createElement("p");
        warning.className = "conflict-warning";

        warning.textContent =
            first.department.toUpperCase() + " " +
            first.course + " (" + first.section + ")" +
            " conflicts with " +
            second.department.toUpperCase() + " " +
            second.course + " (" + second.section + ")" +
            " on " + first.day;

        conflictWarnings.appendChild(warning);
    }
}

function isConflictingClass(meeting, conflicts) {

    for (const conflict of conflicts) {

        if (meeting.id === conflict.first.id || meeting.id === conflict.second.id) {
            return true;
        }
    }
    return false;
}
// Display classes by day
function showWeeklyTimetable(selections, conflicts) {

    weeklyTimetable.replaceChildren();

    const days = ["Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"];

    for (const day of days) {

        const row = document.createElement("tr");

        const dayCell = document.createElement("td");
        dayCell.textContent = day;

        const classCell = document.createElement("td");

        const classes = [];

        // Find all classes on this day
        for (const selection of selections) {

            for (const meeting of selection.meetings) {

                if (meeting.day === day) {

                    classes.push({
                        name: selection.department.toUpperCase() +
                            " " + selection.course +
                            " (" + selection.section + ")",
                        startTime: meeting.startTime,
                        endTime: meeting.endTime,
                        conflicting: isConflictingClass(meeting, conflicts)
                    });
                }
            }
        }

        // Sort classes by starting time
        classes.sort((a, b) =>
            a.startTime.localeCompare(b.startTime)
        );

        for (const item of classes) {

            const p = document.createElement("p");

            // Highlight classes involved in a conflict 
            if (item.conflicting) {
                p.classList.add("conflicting-class");
            }

            p.textContent =
                item.name + " " +
                item.startTime + " - " +
                item.endTime;

            classCell.appendChild(p);
        }

        if (classes.length === 0) {
            classCell.textContent = "No classes";
        }

        row.append(dayCell, classCell);
        weeklyTimetable.appendChild(row);
    }
}
// Generate conflict-free timetables
generatorForm.addEventListener("submit", async function (event) {

    event.preventDefault();

    const courses = [];

    for (const row of generatorCourses.querySelectorAll(
        ".generator-course")) {

        courses.push({
            department: row.querySelector(
                ".generator-department"
            ).value.trim().toLowerCase(),

            course: row.querySelector(
                ".generator-number"
            ).value.trim()
        });
    }

    const request = {
        year: Number(
            document.getElementById("generatorYear").value
        ),

        term: document.getElementById(
            "generatorTerm"
        ).value,

        courses: courses,
        maxResults: 10
    };

    generatorStatus.textContent = "Generating timetables...";
    generatedTimetables.replaceChildren();

    try {

        const response = await fetch(
            "/api/my-timetable/generate", {

            method: "POST",

            headers: {
                "Content-Type": "application/json"
            },

            body: JSON.stringify(request)
        }
        );

        if (!response.ok) {
            throw new Error("Could not generate timetables");
        }

        const timetables = await response.json();

        if (timetables.length === 0) {

            generatorStatus.textContent =
                "No conflict-free timetables found.";

            return;
        }

        generatorStatus.textContent =
            timetables.length + " timetables generated";

        showGeneratedTimetables(timetables);

    } catch (error) {

        generatorStatus.textContent = error.message;
    }
});
function showGeneratedTimetables(timetables) {

    generatedTimetables.replaceChildren();

    let currentIndex = 0;

    function render() {

        generatedTimetables.replaceChildren();

        const timetable = timetables[currentIndex];

        const card = document.createElement("div");
        card.className = "course-card";

        const heading = document.createElement("h3");

        heading.textContent =
            "Timetable " + (currentIndex + 1) +
            " of " + timetables.length;

        card.appendChild(heading);

        const days = ["Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"];

        for (const day of days) {

            const dayHeading = document.createElement("h4");
            dayHeading.textContent = day;

            card.appendChild(dayHeading);

            const classes = [];

            for (const section of timetable) {

                for (const meeting of section.meetings) {

                    if (meeting.day === day) {

                        classes.push({
                            name:
                                section.department.toUpperCase()
                                + " " + section.course
                                + " (" + section.section + ")",

                            startTime: meeting.startTime,
                            endTime: meeting.endTime
                        });
                    }
                }
            }

            classes.sort((a, b) =>
                a.startTime.localeCompare(b.startTime)
            );

            if (classes.length === 0) {

                const p = document.createElement("p");
                p.textContent = "No classes";

                card.appendChild(p);
            }

            for (const item of classes) {

                const p = document.createElement("p");

                p.textContent =
                    item.name + " " +
                    item.startTime + " - " +
                    item.endTime;

                card.appendChild(p);
            }
        }

        const previous = document.createElement("button");
        previous.textContent = "Previous";
        previous.disabled = currentIndex === 0;

        previous.addEventListener("click", function () {
            currentIndex--;
            render();
        });

        const next = document.createElement("button");
        next.textContent = "Next";
        next.disabled =
            currentIndex === timetables.length - 1;

        next.addEventListener("click", function () {
            currentIndex++;
            render();
        });

        const useButton = document.createElement("button");
        useButton.textContent = "Use This Timetable";

        useButton.addEventListener("click", async function () {

            useButton.disabled = true;

            try {

                await saveGeneratedTimetable(timetable);

            } catch (error) {

                generatorStatus.textContent = error.message;

            } finally {

                useButton.disabled = false;
            }
        });

        card.append(previous, next, useButton);

        generatedTimetables.appendChild(card);
    }

    render();
}
async function loadTodayTimetable() {

    todayClasses.replaceChildren();
    lastClassEnd.textContent = "";

    try {

        const response = await fetch(
            "/api/my-timetable/today"
        );

        if (!response.ok) {
            throw new Error("Could not load today's timetable");
        }

        const today = await response.json();

        todayDate.textContent = today.date;

        const classes = [];

        for (const section of today.classes) {

            for (const meeting of section.meetings) {

                classes.push({
                    name:
                        section.department.toUpperCase()
                        + " " + section.course
                        + " (" + section.section + ")",

                    startTime: meeting.startTime,
                    endTime: meeting.endTime,
                    campus: meeting.campus
                });
            }
        }

        classes.sort((a, b) =>
            a.startTime.localeCompare(b.startTime)
        );

        if (classes.length === 0) {

            todayClasses.textContent =
                "No classes scheduled today.";

            return;
        }

        for (const item of classes) {

            const card = document.createElement("div");
            card.className = "course-card";

            const title = document.createElement("h3");
            title.textContent = item.name;

            const time = document.createElement("p");

            time.textContent =
                item.startTime + " - " + item.endTime;

            const campus = document.createElement("p");
            campus.textContent = item.campus;

            card.append(title, time, campus);
            todayClasses.appendChild(card);
        }

        lastClassEnd.textContent =
            "Last class finishes: " + today.lastClassEnd;

    } catch (error) {

        todayClasses.textContent = error.message;
    }
}
// Save the selected generated timetable
async function saveGeneratedTimetable(timetable) {

    const confirmed = window.confirm(
        "Replace your current timetable with this generated timetable?"
    );

    if (!confirmed) {
        return;
    }

    generatorStatus.textContent = "Saving timetable...";

    // Retrieve currently saved sections
    const response = await fetch("/api/my-timetable");

    if (!response.ok) {
        throw new Error("Could not retrieve saved timetable");
    }

    const existingSelections = await response.json();

    // Identify sections using course and section information
    function sectionKey(section) {

        return [
            section.year,
            section.term.toLowerCase(),
            section.department.toLowerCase(),
            section.course.toUpperCase(),
            section.section.toUpperCase()
        ].join("-");
    }

    const generatedKeys = new Set(
        timetable.map(sectionKey)
    );

    const existingKeys = new Set(
        existingSelections.map(sectionKey)
    );

    try {

        // Remove sections not included in the generated timetable
        for (const selection of existingSelections) {

            if (generatedKeys.has(sectionKey(selection))) {
                continue;
            }

            const deleteResponse = await fetch(
                "/api/my-timetable/" + selection.id,
                { method: "DELETE" }
            );

            if (!deleteResponse.ok) {
                throw new Error(
                    "Could not remove " + selection.section
                );
            }
        }

        // Save the new sections
        for (const section of timetable) {

            if (existingKeys.has(sectionKey(section))) {
                continue;
            }

            const selection = {
                year: section.year,
                term: section.term,
                department: section.department,
                course: section.course,
                section: section.section
            };

            const addResponse = await fetch(
                "/api/my-timetable", {

                method: "POST",

                headers: {
                    "Content-Type": "application/json"
                },

                body: JSON.stringify(selection)
            }
            );

            if (!addResponse.ok) {

                throw new Error(
                    "Could not save " +
                    section.department + " " +
                    section.course + " " +
                    section.section
                );
            }
        }

        generatorStatus.textContent =
            "Timetable saved successfully!";

    } finally {

        // Refresh both timetable views, even if saving fails
        await loadSavedCourses();
    }
}


// Load the student's timetable when the page opens
loadSavedCourses();

async function loadWeather() {

    const display = document.getElementById("campusWeather");

    if (!display) return;

    try {
        const response = await fetch(
            "https://api.open-meteo.com/v1/forecast" +
            "?latitude=49.278&longitude=-122.919" +
            "&current=temperature_2m" +
            "&daily=precipitation_probability_max" +
            "&timezone=America%2FVancouver" +
            "&forecast_days=1"
        );

        if (!response.ok) {
            throw new Error("Weather unavailable");
        }

        const data = await response.json();

        display.textContent =
            data.current.temperature_2m + " °C | " +
            "Maximum precipitation probability today: " +
            (data.daily.precipitation_probability_max[0] ?? "Unavailable") +
            (data.daily.precipitation_probability_max[0] == null ? "" : "%");

    } catch (error) {
        display.textContent = "Weather unavailable";
    }
}

loadWeather();
