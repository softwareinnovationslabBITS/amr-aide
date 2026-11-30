package com.analytical.ehr.util;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Normalizes point ages and source intervals to the clinical reporting bands. */
public final class ClinicalAgeGroupNormalizer {
    private static final Pattern RANGE = Pattern.compile("^(\\d+)\\s*(?:-|–|—|to)\\s*(\\d+)(?:\\s*years?)?$", Pattern.CASE_INSENSITIVE);

    private ClinicalAgeGroupNormalizer() { }

    public static String normalize(String sourceGroup, Integer age) {
        if (sourceGroup == null || sourceGroup.isBlank()) return age == null ? null : bucket(age);
        String value = sourceGroup.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (value.matches("(?:above|over|greater than|>=?)\\s*\\d+.*")) {
            Matcher matcher = Pattern.compile("(?:above|over|greater than|>=?)\\s*(\\d+)").matcher(value);
            if (matcher.find()) return bucket(Integer.parseInt(matcher.group(1)));
        }
        if (value.matches("\\d+\\s*(?:\\+|and over|or older|and above).*")) {
            Matcher matcher = Pattern.compile("^(\\d+)").matcher(value);
            if (matcher.find()) return bucket(Integer.parseInt(matcher.group(1)));
        }
        Matcher range = RANGE.matcher(value);
        if (range.matches()) {
            int lower = Integer.parseInt(range.group(1));
            int upper = Integer.parseInt(range.group(2));
            if (upper < lower || upper > 130) return null;
            return bucket(lower + (upper - lower) / 2);
        }
        try {
            int point = Integer.parseInt(value.replaceFirst("(?i)\\s*years?$", "").trim());
            return bucket(point);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String bucket(int age) {
        if (age < 0 || age > 130) return null;
        if (age <= 18) return "0-18";
        if (age <= 64) return "19-64";
        return "65+";
    }
}
