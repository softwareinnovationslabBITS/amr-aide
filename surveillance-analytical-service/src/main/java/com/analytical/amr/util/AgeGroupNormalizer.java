package com.analytical.amr.util;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Maps source surveillance age labels to the six supported reporting groups. */
public final class AgeGroupNormalizer {
    private static final Pattern RANGE = Pattern.compile("^(\\d+)\\s*(?:-|–|—|to)\\s*(\\d+)(?:\\s*years?)?$", Pattern.CASE_INSENSITIVE);
    private AgeGroupNormalizer() { }

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) return "Unknown";
        String value = raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (value.matches("unknown|ng|n/a|na|not reported")) return "Unknown";
        String[] groups = {"0 to 2 Years", "3 to 12 Years", "13 to 18 Years", "19 to 64 Years", "65 to 84 Years", "85+ Years"};
        for (String group : groups) if (value.equals(group.toLowerCase(Locale.ROOT))) return group;
        if (value.matches("(?:85\\s*(?:\\+|and over|or over|and above|or older)|over\\s*85|85 plus)\\s*(?:years?)?")) return groups[5];
        if (value.matches("infant|neonate|newborn")) return groups[0];
        if (value.matches("child|children|pediatric|paediatric")) return groups[1];
        if (value.matches("teen|teenager|adolescent")) return groups[2];
        if (value.matches("adult|adults")) return groups[3];
        if (value.matches("senior|elderly|older adult")) return groups[4];
        try {
            return bucket(Integer.parseInt(value.replaceFirst("(?i)\\s*years?$", "").trim()), groups);
        } catch (NumberFormatException ignored) { }
        Matcher range = RANGE.matcher(value);
        if (range.matches()) {
            int lower = Integer.parseInt(range.group(1));
            int upper = Integer.parseInt(range.group(2));
            if (upper < lower || upper > 130) return "Unknown";
            return bucket(lower + (upper - lower) / 2, groups);
        }
        return "Unknown";
    }

    private static String bucket(int age, String[] groups) {
        if (age < 0 || age > 130) return "Unknown";
        if (age <= 2) return groups[0];
        if (age <= 12) return groups[1];
        if (age <= 18) return groups[2];
        if (age <= 64) return groups[3];
        if (age <= 84) return groups[4];
        return groups[5];
    }
}
