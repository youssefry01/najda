import { expect, test } from "vitest";
import { isCallerPhone, normalizeCallerPhone } from "@/lib/dispatch/phoneNumber";
import { byUrgency, formatWait, isOverdue } from "@/lib/dispatch/urgency";
import { incident, minutesAgo, OMAR } from "../support/data";

test("the most urgent incident is first, then the one waiting longest", () => {
  const list = [
    incident({ id: 1, aiPriority: "LOW", createdAt: minutesAgo(60) }),
    incident({ id: 2, aiPriority: "CRITICAL", createdAt: minutesAgo(1) }),
    incident({ id: 3, aiPriority: null, createdAt: minutesAgo(2) }),
    incident({ id: 4, aiPriority: "CRITICAL", createdAt: minutesAgo(5) }),
    incident({ id: 5, aiPriority: "MEDIUM", createdAt: minutesAgo(30) }),
    incident({ id: 6, aiPriority: "HIGH", createdAt: minutesAgo(1) }),
  ];
  expect(list.sort(byUrgency).map(({ id }) => id)).toEqual([4, 2, 6, 3, 5, 1]);
});

test("a critical incident is overdue after 30 seconds, any other after 90, and never once someone handles it", () => {
  const now = Date.now();
  const since = (seconds: number) => new Date(now - seconds * 1000).toISOString();
  expect(isOverdue(incident({ aiPriority: "CRITICAL", createdAt: since(29) }), now)).toBe(false);
  expect(isOverdue(incident({ aiPriority: "CRITICAL", createdAt: since(30) }), now)).toBe(true);
  expect(isOverdue(incident({ createdAt: since(89) }), now)).toBe(false);
  expect(isOverdue(incident({ createdAt: since(90) }), now)).toBe(true);
  expect(isOverdue(incident({ createdAt: since(900), owner: { ...OMAR, since: since(800) } }), now)).toBe(false);
});

test("waiting time reads like a stopwatch", () => {
  expect([0, 9, 95, 3700].map(formatWait)).toEqual(["0:00", "0:09", "1:35", "1:01:40"]);
});

test("a caller's number is accepted however it is typed", () => {
  expect(normalizeCallerPhone("010 1234-5678")).toBe("01012345678");
  expect(normalizeCallerPhone("٠١٠١٢٣٤٥٦٧٨")).toBe("01012345678");
  expect(["01012345678", "+20223456789", "122"].every(isCallerPhone)).toBe(true);
  expect(["", "12", "call me"].some(isCallerPhone)).toBe(false);
});
