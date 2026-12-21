// Backend dates come as "YYYY-MM-DD" strings. new Date("2026-11-06") is
// parsed as UTC midnight, which can roll back to the previous day once the
// browser converts it to the user's local time zone. Splitting the string
// ourselves and building the Date from local year/month/day avoids that.
function parseIsoDate(isoDateString) {
    const [year, month, day] = isoDateString.split("-").map(Number);
    return new Date(year, month - 1, day);
}

// The other direction. date.toISOString() would give the UTC date, which is
// already tomorrow during the evening in the US.
function toIsoDate(date) {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, "0");
    const day = String(date.getDate()).padStart(2, "0");
    return `${year}-${month}-${day}`;
}

export function todayIso() {
    return toIsoDate(new Date());
}

export function formatFriendlyDate(isoDateString, { includeYear = true } = {}) {
    return parseIsoDate(isoDateString).toLocaleDateString(undefined, {
        weekday: "short",
        month: "short",
        day: "numeric",
        ...(includeYear ? { year: "numeric" } : {}),
    });
}

// "Jan 4", or "Jan 4, 2026" for another year than this one.
export function formatShortDate(isoDateString) {
    const isThisYear = isoDateString.slice(0, 4) === todayIso().slice(0, 4);
    return parseIsoDate(isoDateString).toLocaleDateString(undefined, {
        month: "short",
        day: "numeric",
        ...(isThisYear ? {} : { year: "numeric" }),
    });
}

// "Jan 11", never with the year: for labels like "Since Jan 11".
export function formatMonthDay(isoDateString) {
    return parseIsoDate(isoDateString).toLocaleDateString(undefined, { month: "short", day: "numeric" });
}

// "Thursday, January 7"
export function formatLongDate(isoDateString) {
    return parseIsoDate(isoDateString).toLocaleDateString(undefined, {
        weekday: "long",
        month: "long",
        day: "numeric",
    });
}

// 1 = Monday ... 7 = Sunday, like the backend. JavaScript's getDay() starts
// the week on Sunday with 0.
export function dayOfWeek(isoDateString) {
    return parseIsoDate(isoDateString).getDay() || 7;
}

// The seven dates, Monday to Sunday, of the week that contains this date.
export function weekDates(isoDateString) {
    const date = parseIsoDate(isoDateString);
    const mondayOffset = 1 - dayOfWeek(isoDateString);
    return Array.from({ length: 7 }, (_, index) =>
        toIsoDate(
            new Date(date.getFullYear(), date.getMonth(), date.getDate() + mondayOffset + index)
        )
    );
}

// addDays("2027-01-04", -7) -> "2026-12-28"
export function addDays(isoDateString, days) {
    const date = parseIsoDate(isoDateString);
    return toIsoDate(new Date(date.getFullYear(), date.getMonth(), date.getDate() + days));
}

// The name of weekday 1-7. January 1, 2024 was a Monday.
export function weekdayName(dayNumber, style = "long") {
    return new Date(2024, 0, dayNumber).toLocaleDateString(undefined, { weekday: style });
}

// "17:15:00" -> "5:15 PM", in the phone's own format.
export function formatTime(timeString) {
    const [hours, minutes] = timeString.split(":").map(Number);
    return new Date(2024, 0, 1, hours, minutes).toLocaleTimeString(undefined, {
        hour: "numeric",
        minute: "2-digit",
    });
}
