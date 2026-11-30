package com.aide.ingestion.service;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared, deterministic age categorization for the two analytics domains. */
public final class CanonicalAgeGroups {
    private static final Pattern RANGE = Pattern.compile("^(\\d+)\\s*(?:-|–|—|to)\\s*(\\d+)(?:\\s*years?)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER = Pattern.compile("^\\d+(?:\\.0+)?(?:\\s*years?)?$", Pattern.CASE_INSENSITIVE);
    private static final String[] SURVEILLANCE = {
            "0 to 2 Years", "3 to 12 Years", "13 to 18 Years", "19 to 64 Years", "65 to 84 Years", "85+ Years"
    };

    private CanonicalAgeGroups() { }

    public static String surveillance(Object raw) {
        if (raw == null) return null;
        String value = raw.toString().trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (value.isEmpty() || value.equals("unknown") || value.equals("ng") || value.equals("n/a") || value.equals("na")) return null;
        for (String canonical : SURVEILLANCE) if (value.equals(canonical.toLowerCase(Locale.ROOT))) return canonical;
        if (value.matches("(?:85\\s*(?:\\+|and over|or over|and above|or older)|over\\s*85|85 plus)\\s*(?:years?)?")) return SURVEILLANCE[5];
        if (value.matches("infant|neonate|newborn")) return SURVEILLANCE[0];
        if (value.matches("child|children|pediatric|paediatric")) return SURVEILLANCE[1];
        if (value.matches("teen|teenager|adolescent")) return SURVEILLANCE[2];
        if (value.matches("adult|adults")) return SURVEILLANCE[3];
        if (value.matches("senior|elderly|older adult")) return SURVEILLANCE[4];

        Integer point = point(value);
        if (point != null) return surveillanceBucket(point);
        Matcher range = RANGE.matcher(value);
        if (range.matches()) {
            int lower = Integer.parseInt(range.group(1));
            int upper = Integer.parseInt(range.group(2));
            if (upper < lower || upper > 130) return null;
            int midpoint = lower + (upper - lower) / 2;
            return surveillanceBucket(midpoint);
        }
        return null;
    }

    public static String clinical(Object raw, Integer numericAge) {
        if (raw == null || raw.toString().isBlank()) return numericAge == null ? null : clinicalBucket(numericAge);
        String value = raw.toString().trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (value.equals("unknown") || value.equals("ng") || value.equals("n/a") || value.equals("na")) return null;
        Integer point = point(value);
        if (point != null) return clinicalBucket(point);
        if (value.matches("(?:above|over|greater than|>=?)\\s*\\d+.*")) {
            Matcher m = Pattern.compile("(?:above|over|greater than|>=?)\\s*(\\d+)").matcher(value);
            if (m.find()) return clinicalBucket(Integer.parseInt(m.group(1)));
        }
        if (value.matches("\\d+\\s*(?:\\+|and over|or older|and above).*")) {
            Matcher m = Pattern.compile("^(\\d+)").matcher(value);
            if (m.find()) return clinicalBucket(Integer.parseInt(m.group(1)));
        }
        Matcher range = RANGE.matcher(value);
        if (range.matches()) {
            int lower = Integer.parseInt(range.group(1));
            int upper = Integer.parseInt(range.group(2));
            if (upper < lower || upper > 130) return null;
            return clinicalBucket(lower + (upper - lower) / 2);
        }
        return null;
    }

    private static Integer point(String value) {
        if (!NUMBER.matcher(value).matches()) return null;
        try {
            int age = new BigDecimal(value.replaceAll("(?i)\\s*years?$", "").trim()).intValueExact();
            return age >= 0 && age <= 130 ? age : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String surveillanceBucket(int age) {
        if (age < 0 || age > 130) return null;
        if (age <= 2) return SURVEILLANCE[0];
        if (age <= 12) return SURVEILLANCE[1];
        if (age <= 18) return SURVEILLANCE[2];
        if (age <= 64) return SURVEILLANCE[3];
        if (age <= 84) return SURVEILLANCE[4];
        return SURVEILLANCE[5];
    }

    private static String clinicalBucket(int age) {
        if (age < 0 || age > 130) return null;
        if (age <= 18) return "0-18";
        if (age <= 64) return "19-64";
        return "65+";
    }
}
