package com.reviewremote.helper.wording;

import java.text.DateFormatSymbols;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Days, months, languages and countries, which English says without "the". */
final class EnglishNames {
    private EnglishNames() {}

    private static final Set<String> ALL = new HashSet<>();
    static {
        DateFormatSymbols dates = new DateFormatSymbols(Locale.ENGLISH);
        ALL.addAll(Arrays.asList(dates.getWeekdays()));
        ALL.addAll(Arrays.asList(dates.getMonths()));
        for (String code : Locale.getISOLanguages()) ALL.add(new Locale(code).getDisplayLanguage(Locale.ENGLISH));
        for (String code : Locale.getISOCountries()) ALL.add(new Locale("", code).getDisplayCountry(Locale.ENGLISH));
    }

    static boolean contains(String name) {
        return ALL.contains(name);
    }

    static boolean containsAll(Collection<String> names) {
        return ALL.containsAll(names);
    }
}
