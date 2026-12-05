package com.shoplocker.fssai.service;

import com.shoplocker.fssai.event.AccountCredentialsEvent;
import com.shoplocker.fssai.repository.OnboardingJobRepository;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("CredentialMailService template")
class CredentialMailServiceTest {

    @Test
    @DisplayName("contains logo, welcome, setup link and footer")
    void buildsTemplate() {
        CredentialMailService service = new CredentialMailService(
                null, mock(OnboardingJobRepository.class));
        ReflectionTestUtils.setField(service, "playStoreUrl",
                "https://play.google.com/store/apps/details?id=com.iadv.dukaanlocker&pcampaignid=web_share");

        String html = service.buildHtml(new AccountCredentialsEvent(
                1L, 2L, "owner@example.com", "https://example.com/setup?token=abc", "OM PRAKASH", "NEW TYRES HOUSE",
                "1234567890", false, false, "9876543210"));

        assertThat(html)
                .contains("cid:dukaanlockerLogo")
                .contains("DukaanLocker")
                .contains("Welcome to DukaanLocker")
                .contains("A secure business document vault for your business")
                .contains("Set up my account")
                .contains("https://example.com/setup?token=abc")
                .contains("renewed successfully")
                .contains("https://play.google.com/store/apps/details?id=com.iadv.dukaanlocker&amp;pcampaignid=web_share")
                .contains("system-generated mail")
                .contains("A product of IndiaAdvocacy")
                .contains("Copyright &copy; 2026");
    }

    @Test
    @DisplayName("does not email when contact email is pending")
    void skipsGeneratedContact() {
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        JavaMailSender sender = mock(JavaMailSender.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        CredentialMailService service = new CredentialMailService(
                provider, mock(OnboardingJobRepository.class));
        ReflectionTestUtils.setField(service, "mailHost", "smtp.gmail.com");

        service.onAccountCreated(new AccountCredentialsEvent(
                1L, 2L, "generated@gmail.com", "https://example.com/setup?token=abc", "OWNER", "SHOP", "1234567890",
                true, true, "9876543210"));

        verify(sender, never()).send(any(MimeMessage.class));
    }
}
