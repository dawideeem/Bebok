package com.socialapp.config;

import java.util.Arrays;
import java.util.List;

final class FrontendOrigins {
    private FrontendOrigins() {
    }

    static List<String> parse(String configuredOrigins) {
        var origins = Arrays.stream(configuredOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .distinct()
                .toList();
        if (origins.isEmpty()) {
            throw new IllegalArgumentException("At least one frontend origin must be configured.");
        }
        return origins;
    }
}
