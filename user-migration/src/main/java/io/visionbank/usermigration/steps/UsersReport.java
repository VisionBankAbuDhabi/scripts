package io.visionbank.usermigration.steps;

import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Counters collected during a step and logged at the end (also in a dry run). Holds legacy ids and counts
 * only, never personal data, so it is safe to log.
 */
class UsersReport {

    private static final int MAX_LISTED = 50;

    private final String title;
    private final Map<String, Integer> counts = new TreeMap<>();
    private final List<String> problems = new ArrayList<>();

    UsersReport(String title) {
        this.title = title;
    }

    void count(String key) {
        counts.merge(key, 1, Integer::sum);
    }

    void problem(String text) {
        count("problems");
        if (problems.size() < MAX_LISTED) {
            problems.add(text);
        }
    }

    void rejectedUser(UUID legacyUserId, String reason) {
        count("users rejected: " + reason);
        problem("legacy user " + legacyUserId + " skipped: " + reason);
    }

    void log(Logger log) {
        StringBuilder sb = new StringBuilder(title + ":");
        counts.forEach((k, v) -> sb.append("\n  ").append(k).append(": ").append(v));
        if (!problems.isEmpty()) {
            sb.append("\nProblems (first ").append(MAX_LISTED).append("):");
            problems.forEach(p -> sb.append("\n  - ").append(p));
        }
        log.info(sb.toString());
    }
}
