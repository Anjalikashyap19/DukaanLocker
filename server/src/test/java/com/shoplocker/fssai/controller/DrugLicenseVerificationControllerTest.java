package com.shoplocker.fssai.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Method;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class DrugLicenseVerificationControllerTest {

    private final DrugLicenseVerificationController controller =
            new DrugLicenseVerificationController(null, null, null);

    @Test
    void parsesStateDrugsExpiryDateFormat() throws Exception {
        assertEquals(LocalDateTime.of(2031, 8, 17, 0, 0), parse("17-Aug-2031"));
    }

    @Test
    void parsesNumericAndIsoDates() throws Exception {
        assertEquals(LocalDateTime.of(2031, 8, 17, 0, 0), parse("17-08-2031"));
        assertEquals(LocalDateTime.of(2031, 8, 17, 0, 0), parse("2031-08-17"));
    }

    @Test
    void returnsNullForUnsupportedDates() throws Exception {
        assertNull(parse("not-a-date"));
    }

    private LocalDateTime parse(String value) throws Exception {
        Method parseExpiryDate = DrugLicenseVerificationController.class.getDeclaredMethod(
                "parseExpiryDate", String.class);
        parseExpiryDate.setAccessible(true);
        return (LocalDateTime) parseExpiryDate.invoke(controller, value);
    }
}
