import { useEffect, useState } from "react";
import { todayIso } from "../dateUtils";

// The phone's local date as "YYYY-MM-DD". An installed app can stay open in
// the background overnight, so the date is checked again when you come back.
export function useToday() {
    const [today, setToday] = useState(todayIso);

    useEffect(() => {
        const check = () => setToday(todayIso());
        document.addEventListener("visibilitychange", check);
        return () => document.removeEventListener("visibilitychange", check);
    }, []);

    return today;
}
