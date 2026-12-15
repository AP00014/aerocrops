package com.example.aerocrops;

import com.example.aerocrops.common.TimeFormatUtils;

import org.junit.Test;

import java.util.Date;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class TimeFormatUtilsTest {

    @Test
    public void parseIsoTimestamp_supportsUtcZ() {
        Date parsed = TimeFormatUtils.parseIsoTimestamp("2026-12-15T10:30:00.123Z");
        assertNotNull(parsed);
    }

    @Test
    public void parseIsoTimestamp_supportsSupabaseMicrosecondsAndOffset() {
        Date parsed = TimeFormatUtils.parseIsoTimestamp("2026-12-15T10:30:00.123456+00:00");
        assertNotNull(parsed);
    }

    @Test
    public void parseIsoTimestamp_returnsNullOnInvalidOrEmpty() {
        assertNull(TimeFormatUtils.parseIsoTimestamp(null));
        assertNull(TimeFormatUtils.parseIsoTimestamp(""));
        assertNull(TimeFormatUtils.parseIsoTimestamp("not-a-timestamp"));
    }

    @Test
    public void formatRelativeTime_handlesEmptyInput() {
        assertEquals("", TimeFormatUtils.formatRelativeTime(null));
        assertEquals("", TimeFormatUtils.formatRelativeTime(""));
    }
}
