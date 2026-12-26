package com.shoplocker.fssai.service;

import com.shoplocker.fssai.entity.OnboardingJob;
import com.shoplocker.fssai.entity.OnboardingJobStatus;
import com.shoplocker.fssai.repository.OnboardingJobRepository;
import com.shoplocker.fssai.repository.UserRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("FssaiOnboardingService password derivation")
class FssaiOnboardingServiceTest {

    @Test
    @DisplayName("uses the first name with honorifics removed")
    void derivesFromFirstName() {
        assertThat(FssaiOnboardingService.passwordFor("MR. KAMLA JANGALI YADAV")).isEqualTo("KAMLA@123");
        assertThat(FssaiOnboardingService.passwordFor("OM PRAKASH GOSWAMI")).isEqualTo("OM@123");
        assertThat(FssaiOnboardingService.passwordFor("Smt. Anita Sharma")).isEqualTo("Anita@123");
    }

    @Test
    @DisplayName("falls back when no usable name is present")
    void fallsBack() {
        assertThat(FssaiOnboardingService.passwordFor(null)).isEqualTo("User@123");
        assertThat(FssaiOnboardingService.passwordFor("  ")).isEqualTo("User@123");
    }

    @Test
    @DisplayName("generates a unique ownerfirstname@gmail.com placeholder")
    void placeholderEmail() {
        UserRepository users = mock(UserRepository.class);
        FssaiOnboardingService service = new FssaiOnboardingService(null, users, null, null,
                null, null, null, null, null, null, null);

        assertThat(service.generatePlaceholderEmail("SUMAN P S")).isEqualTo("suman@gmail.com");

        when(users.existsByEmailId("suman@gmail.com")).thenReturn(true);
        assertThat(service.generatePlaceholderEmail("SUMAN P S")).isEqualTo("suman1@gmail.com");
        assertThat(service.generatePlaceholderEmail("123")).isEqualTo("owner@gmail.com");
    }

    @Test
    @DisplayName("generates an unused 10-digit placeholder mobile")
    void placeholderMobile() {
        UserRepository users = mock(UserRepository.class);
        FssaiOnboardingService service = new FssaiOnboardingService(null, users, null, null,
                null, null, null, null, null, null, null);

        String mobile = service.generatePlaceholderMobile();
        assertThat(mobile).matches("^[6-9]\\d{9}$");
    }

    @Test
    @DisplayName("reads the real contact mobile from the licence lookup JSON")
    void looksUpContactMobile() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/", exchange -> {
            byte[] body = ("{\"details\":{\"contactMobile\":\"8682981642\","
                    + "\"contactEmail\":\"owner@example.com\"}}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            FssaiOnboardingService service = new FssaiOnboardingService(null, null, null, null,
                    null, null, null, null, null, null, null);
            ReflectionTestUtils.setField(service, "contactLookupUrl",
                    "http://localhost:" + server.getAddress().getPort() + "/?lic_num=");

            FssaiOnboardingService.ContactLookup result = service.lookupContact("22425449000148");
            assertThat(result.mobile()).isEqualTo("8682981642");
            assertThat(result.email()).isEqualTo("owner@example.com");
            assertThat(result.rateLimited()).isFalse();
            assertThat(service.lookupMobile("22425449000148")).isEqualTo("8682981642");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("treats a 429 as rate-limited without retrying and pauses further lookups")
    void handles429WithoutRetry() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            byte[] body = "{\"error\":\"Daily request limit exceeded\"}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(429, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            FssaiOnboardingService service = new FssaiOnboardingService(null, null, null, null,
                    null, null, null, null, null, null, null);
            ReflectionTestUtils.setField(service, "contactLookupUrl",
                    "http://localhost:" + server.getAddress().getPort() + "/?lic_num=");
            ReflectionTestUtils.setField(service, "contactLookupCooldownMs", 60_000L);

            FssaiOnboardingService.ContactLookup result = service.lookupContact("22425449000148");
            assertThat(result.rateLimited()).isTrue();
            assertThat(result.mobile()).isNull();
            assertThat(calls).hasValue(1);

            FssaiOnboardingService.ContactLookup duringCooldown =
                    service.lookupContact("22425449000149");
            assertThat(duringCooldown.rateLimited()).isTrue();
            assertThat(calls).hasValue(1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("re-queues skipped jobs only when their file is in today's feed")
    void requeuesOnlyFeedSkippedJobs() {
        OnboardingJobRepository jobs = mock(OnboardingJobRepository.class);
        FssaiOnboardingService service = new FssaiOnboardingService(jobs, null, null, null,
                null, null, null, null, null, null, null);
        OnboardingJob today = new OnboardingJob("today.pdf");
        today.setStatus(OnboardingJobStatus.SKIPPED_NO_MOBILE);
        when(jobs.findByStatusAndFileNameInAndUpdatedAtBetween(
                eq(OnboardingJobStatus.SKIPPED_NO_MOBILE), any(),
                any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(today));

        List<String> names = service.requeueSkippedNoMobileJobs(List.of("today.pdf", "other.pdf"));

        assertThat(names).containsExactly("today.pdf");
        assertThat(today.getStatus()).isEqualTo(OnboardingJobStatus.FAILED);
        assertThat(today.getAttempts()).isZero();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<String>> files = ArgumentCaptor.forClass(Collection.class);
        verify(jobs).findByStatusAndFileNameInAndUpdatedAtBetween(
                eq(OnboardingJobStatus.SKIPPED_NO_MOBILE), files.capture(),
                any(LocalDateTime.class), any(LocalDateTime.class));
        assertThat(files.getValue()).containsExactlyInAnyOrder("today.pdf", "other.pdf");
        verify(jobs).save(today);
    }

    @Test
    @DisplayName("returns nothing when today's feed has no files")
    void requeuesNothingForEmptyFeed() {
        OnboardingJobRepository jobs = mock(OnboardingJobRepository.class);
        FssaiOnboardingService service = new FssaiOnboardingService(jobs, null, null, null,
                null, null, null, null, null, null, null);

        assertThat(service.requeueSkippedNoMobileJobs(List.of())).isEmpty();
        verifyNoInteractions(jobs);
    }
}
