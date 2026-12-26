package com.soprag.constant;

import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class JobRoleConstant {

    public static final String HR = "hr";

    public static final String PROCESS = "process";

    public static final String EQUIPMENT = "equipment";

    public static final String OPERATOR = "operator";

    public static final List<String> ALL = List.of(HR, PROCESS, EQUIPMENT, OPERATOR);

    private static final Set<String> ALL_SET = Set.copyOf(ALL);

    private JobRoleConstant() {
    }

    public static boolean isValid(String jobRole) {
        return jobRole != null && ALL_SET.contains(jobRole.trim().toLowerCase(Locale.ROOT));
    }

    public static String normalize(String jobRole) {
        if (jobRole == null) {
            return null;
        }
        String value = jobRole.trim().toLowerCase(Locale.ROOT);
        return ALL_SET.contains(value) ? value : null;
    }
}
