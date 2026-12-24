package com.reviewremote.helper.wording;

import java.util.LinkedHashMap;
import java.util.Map;

/** Reads the small tables in this package, which are written as "key=value" to keep them readable. */
final class KeyValues {
    private KeyValues() {}

    static Map<String, String> parse(String table, String separator) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String entry : table.split(separator)) {
            int equals = entry.indexOf('=');
            values.put(entry.substring(0, equals), entry.substring(equals + 1));
        }
        return values;
    }
}
