package com.shoplocker.fssai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

import com.shoplocker.fssai.dto.DrugLicenseVerificationResponse;

class DrugLicenseVerificationServiceTest {

    private static final String LICENSE_NUMBER = "RLF20AP2026007296";

    private static final String LIVE_RESPONSE = """
            {
              "str_ondls_licence_no": "RLF20AP2026007296",
              "licence_status": "Active",
              "licence_form_no": "Form 20",
              "full_address": "Door No 1-2-3, Main Road, Vizianagaram, Andhra Pradesh - 535216",
              "dt_curr_validity_date": "17-Aug-2031",
              "num_licence_id": 123456,
              "institute_name": "APOLLO PHARMACY(A UNIT OF APOLLO PHARMACIES LIMITED)",
              "num_is_tech_person_applicable": true
            }
            """;

    private final DrugLicenseVerificationService service = new DrugLicenseVerificationService(null);

    @Test
    void mapsLiveStateDrugsResponseFields() throws Exception {
        DrugLicenseVerificationResponse response = parse(LIVE_RESPONSE, LICENSE_NUMBER);

        assertTrue(response.isSuccess());
        assertEquals(LICENSE_NUMBER, response.getLicenseNumber());
        assertEquals("APOLLO PHARMACY(A UNIT OF APOLLO PHARMACIES LIMITED)", response.getLicenseHolderName());
        assertEquals("Form 20", response.getLicenseForm());
        assertEquals("Active", response.getStatus());
        assertEquals(Boolean.TRUE, response.getLicenseActive());
        assertEquals("17-Aug-2031", response.getExpiryDate());
        assertTrue(response.getPremises().contains("Andhra Pradesh"));
        assertNull(response.getIssueDate());
        assertNull(response.getKindOfBusiness());
    }

    @Test
    void acceptsWrappedRecordPayload() throws Exception {
        String body = "{\"record\":[" + LIVE_RESPONSE + "]}";

        DrugLicenseVerificationResponse response = parse(body, LICENSE_NUMBER);

        assertTrue(response.isSuccess());
        assertEquals(LICENSE_NUMBER, response.getLicenseNumber());
        assertEquals("Form 20", response.getLicenseForm());
    }

    @Test
    void rejectsResponseForAnotherLicenseNumber() throws Exception {
        String body = LIVE_RESPONSE.replace("RLF20AP2026007296", "RLF20AP2026009999");

        DrugLicenseVerificationResponse response = parse(body, LICENSE_NUMBER);

        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("different license number"));
    }

    @Test
    void reportsUpstreamErrorPayload() throws Exception {
        DrugLicenseVerificationResponse response = parse("{\"error\":\"License not found\"}", LICENSE_NUMBER);

        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("License not found"));
    }

    @Test
    void stripsControlCharactersFromMappedFields() throws Exception {
        String body = LIVE_RESPONSE.replace(
                "APOLLO PHARMACY(A UNIT OF APOLLO PHARMACIES LIMITED)",
                "APOLLO\\u0000 PHARMACY");

        DrugLicenseVerificationResponse response = parse(body, LICENSE_NUMBER);

        assertTrue(response.isSuccess());
        assertEquals("APOLLO PHARMACY", response.getLicenseHolderName());
    }

    private DrugLicenseVerificationResponse parse(String body, String licenseNumber) throws Exception {
        Method parse = DrugLicenseVerificationService.class.getDeclaredMethod(
                "parseResponse", String.class, String.class);
        parse.setAccessible(true);
        return (DrugLicenseVerificationResponse) parse.invoke(service, body, licenseNumber);
    }
}
