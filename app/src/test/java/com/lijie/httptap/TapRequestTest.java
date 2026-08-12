package com.lijie.httptap;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class TapRequestTest {
    @Test
    public void parsesValidCoordinates() {
        TapRequest request = TapRequest.parse("/tap?x=123&y=456&token=abc", "abc", 1080, 2400);
        assertEquals(123, request.x);
        assertEquals(456, request.y);
    }

    @Test
    public void rejectsUnsafeRequests() {
        assertThrows(IllegalArgumentException.class,
                () -> TapRequest.parse("/tap?x=1&y=2&token=wrong", "abc", 1080, 2400));
        assertThrows(IllegalArgumentException.class,
                () -> TapRequest.parse("/tap?x=1080&y=2&token=abc", "abc", 1080, 2400));
        assertThrows(IllegalArgumentException.class,
                () -> TapRequest.parse("/other?x=1&y=2&token=abc", "abc", 1080, 2400));
    }
}
