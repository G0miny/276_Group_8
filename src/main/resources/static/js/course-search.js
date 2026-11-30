const courseForm = document.getElementById("courseForm");
const courseResults = document.getElementById("courseResults");
const searchStatus = document.getElementById("searchStatus");

const searchButton = courseForm.querySelector('button[type="submit"]');

let searchController = null;
let searchVersion = 0;

let clearSearchButton = document.getElementById("clearSearch");

if (!clearSearchButton) {
    clearSearchButton = document.createElement("button");
    clearSearchButton.id = "clearSearch";
    clearSearchButton.type = "button";
    clearSearchButton.textContent = "Clear Search";

    courseForm.appendChild(clearSearchButton);
}

function displayValue(value, fallback) {
    return value == null || String(value).trim() === ""
        ? fallback
        : String(value);
}

function cancelSearch() {
    searchVersion++;

    if (searchController) {
        searchController.abort();
    }

    searchButton.disabled = false;
    searchButton.textContent = "Search Courses";
}

clearSearchButton.addEventListener("click", function() {

    cancelSearch();

    document.getElementById("department").value = "";
    document.getElementById("course").value = "";

    courseResults.replaceChildren();
    searchStatus.textContent = "";

    document.getElementById("department").focus();
});

courseForm.addEventListener("submit", async function(event) {

    event.preventDefault();

    cancelSearch();
    courseResults.replaceChildren();

    const year = document.getElementById("year").value.trim();
    const term = document.getElementById("term").value;
    const department = document.getElementById("department").value.trim();
    const course = document.getElementById("course").value.trim();

    if (!year || !term || !department || !course) {
        searchStatus.textContent = "Please complete all search fields.";
        return;
    }

    if (!/^\d{4}$/.test(year) ||
        Number(year) < 1965 ||
        Number(year) > 2100) {

        searchStatus.textContent = "Please enter a valid year.";
        return;
    }

    if (!["fall", "spring", "summer"].includes(term)) {
        searchStatus.textContent = "Please select a valid term.";
        return;
    }

    if (!/^[a-z]+$/i.test(department)) {
        searchStatus.textContent = "Department must contain letters only.";
        return;
    }

    if (!/^\d{3}[a-z]?$/i.test(course)) {
        searchStatus.textContent = "Please enter a valid course number.";
        return;
    }

    const params = new URLSearchParams({
        year: year,
        term: term,
        department: department.toLowerCase(),
        course: course.toUpperCase()
    });

    const currentVersion = searchVersion;

    searchController = new AbortController();

    searchButton.disabled = true;
    searchButton.textContent = "Searching...";
    searchStatus.textContent = "Searching...";

    try {

        const response = await fetch("/api/courses?" + params, {
            signal: searchController.signal
        });

        if (response.status === 404) {
            throw new Error("No courses found. Check your search details.");
        }

        if (!response.ok) {
            throw new Error("Could not retrieve courses. Please try again.");
        }

        const sections = await response.json();

        if (currentVersion !== searchVersion) {
            return;
        }

        if (!Array.isArray(sections)) {
            throw new Error("The server returned invalid course information.");
        }

        const seenSections = new Set();

        const validSections = sections.filter(section => {

            if (!section || typeof section !== "object") {
                return false;
            }

            const identifier = displayValue(
                section.value,
                displayValue(section.text, "")
            );

            if (!identifier || seenSections.has(identifier)) {
                return false;
            }

            seenSections.add(identifier);

            return true;
        });

        if (validSections.length === 0) {
            searchStatus.textContent = "No valid course sections found.";
            return;
        }

        searchStatus.textContent =
            validSections.length +
            (validSections.length === 1
                ? " section found"
                : " sections found");

        for (const section of validSections) {

            const card = document.createElement("div");
            card.className = "course-card";

            const title = document.createElement("h3");

            title.textContent =
                department.toUpperCase() + " " +
                course.toUpperCase() + " - " +
                displayValue(section.title, "Title unavailable");

            const info = document.createElement("p");

            info.textContent =
                "Section: " +
                displayValue(section.text,
                    displayValue(section.value, "Unavailable")) +
                " | Type: " +
                displayValue(section.sectionCode, "Unavailable");

            card.append(title, info);
            courseResults.appendChild(card);
        }

    } catch (error) {

        if (error.name === "AbortError" ||
            currentVersion !== searchVersion) {
            return;
        }

        courseResults.replaceChildren();

        if (error instanceof SyntaxError) {
            searchStatus.textContent =
                "The server returned an unreadable response.";

        } else if (error instanceof TypeError) {
            searchStatus.textContent =
                "Unable to connect to the server. Please try again.";

        } else {
            searchStatus.textContent = error.message;
        }

    } finally {

        if (currentVersion === searchVersion) {
            searchButton.disabled = false;
            searchButton.textContent = "Search Courses";
        }
    }
});