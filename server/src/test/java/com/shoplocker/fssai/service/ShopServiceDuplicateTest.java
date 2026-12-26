package com.shoplocker.fssai.service;

import com.shoplocker.fssai.entity.Document;
import com.shoplocker.fssai.entity.DocumentType;
import com.shoplocker.fssai.entity.Shop;
import com.shoplocker.fssai.exception.FailureCode;
import com.shoplocker.fssai.exception.FssaiException;
import com.shoplocker.fssai.repository.DocumentRepository;
import com.shoplocker.fssai.repository.ShopRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Guards against the same paperwork being filed under a second shop of the
 * same account: {@link ShopService#assertDocumentNotReused} is content-
 * addressed, so the very same file cannot be uploaded to two shops. Shop
 * names may repeat across branches; documents may not.
 */
class ShopServiceDuplicateTest {

    private static final String HASH = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08";

    private ShopRepository shopRepository;
    private DocumentRepository documentRepository;
    private ShopService service;

    @BeforeEach
    void setUp() {
        shopRepository = mock(ShopRepository.class);
        documentRepository = mock(DocumentRepository.class);
        service = new ShopService();
        ReflectionTestUtils.setField(service, "shopRepository", shopRepository);
        ReflectionTestUtils.setField(service, "documentRepository", documentRepository);
    }

    private static Shop shop(Long id, String name) {
        Shop s = new Shop();
        s.setShopName(name);
        if (id != null) {
            ReflectionTestUtils.setField(s, "id", id);
        }
        return s;
    }

    // ========================================================================
    // assertDocumentNotReused
    // ========================================================================

    @Nested
    @DisplayName("assertDocumentNotReused — the same file under two shops")
    class DocumentReuse {

        private Document collidingDocument(String otherShopName) {
            Shop other = shop(99L, otherShopName);
            Document d = new Document(other, DocumentType.TRADE_LICENSE);
            return d;
        }

        @Test
        @DisplayName("identical bytes on another shop of the same account are rejected")
        void sameBytesOnOtherShopRejected() {
            when(documentRepository.findByContentHashForOtherShopOfSameOwner(HASH, 5L))
                    .thenReturn(List.of(collidingDocument("New Market")));

            assertThatThrownBy(() -> service.assertDocumentNotReused(5L, HASH))
                    .isInstanceOfSatisfying(FssaiException.class, e -> {
                        assertThat(e.getFailureCode()).isEqualTo(FailureCode.DUPLICATE_DOCUMENT);
                        assertThat(e.getMessage()).contains("New Market");
                        assertThat(e.getMessage()).contains("already filed");
                    });
        }

        @Test
        @DisplayName("no collision elsewhere means the upload proceeds")
        void noCollisionAllowed() {
            when(documentRepository.findByContentHashForOtherShopOfSameOwner(HASH, 5L))
                    .thenReturn(List.of());

            assertThatCode(() -> service.assertDocumentNotReused(5L, HASH))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("a null hash means nothing to compare and never queries")
        void nullHashSkipsTheLookup() {
            assertThatCode(() -> service.assertDocumentNotReused(5L, null))
                    .doesNotThrowAnyException();
            verify(documentRepository, never())
                    .findByContentHashForOtherShopOfSameOwner(anyString(), anyLong());
        }

        @Test
        @DisplayName("a blank hash means nothing to compare and never queries")
        void blankHashSkipsTheLookup() {
            assertThatCode(() -> service.assertDocumentNotReused(5L, "   "))
                    .doesNotThrowAnyException();
            verify(documentRepository, never())
                    .findByContentHashForOtherShopOfSameOwner(anyString(), anyLong());
        }

        @Test
        @DisplayName("the query is always scoped to the shop being uploaded to")
        void lookupIsScopedToTheTargetShop() {
            when(documentRepository.findByContentHashForOtherShopOfSameOwner(HASH, 5L))
                    .thenReturn(List.of());

            service.assertDocumentNotReused(5L, HASH);

            verify(documentRepository).findByContentHashForOtherShopOfSameOwner(HASH, 5L);
        }
    }
}
