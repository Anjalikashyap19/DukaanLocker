package com.shoplocker.fssai.scheduler;

import com.shoplocker.fssai.entity.Shop;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("NotificationCopy.shopLabel")
class NotificationCopyTest {

    @Test
    @DisplayName("Shows shop name with branch and city")
    void shopNameWithBranchAndCity() {
        assertThat(NotificationCopy.shopLabel("Diya Biriyani", "Main", "Chennai"))
                .isEqualTo("Diya Biriyani (Main, Chennai)");
    }

    @Test
    @DisplayName("Skips blank branch or city parts")
    void skipsBlankParts() {
        assertThat(NotificationCopy.shopLabel("Diya Biriyani", "Main", " "))
                .isEqualTo("Diya Biriyani (Main)");
        assertThat(NotificationCopy.shopLabel("Diya Biriyani", null, "Chennai"))
                .isEqualTo("Diya Biriyani (Chennai)");
        assertThat(NotificationCopy.shopLabel("Diya Biriyani", null, null))
                .isEqualTo("Diya Biriyani");
    }

    @Test
    @DisplayName("Reads branch and city from the Shop entity")
    void readsFromShopEntity() {
        Shop shop = new Shop();
        shop.setShopName("Diya Biriyani");
        shop.setBranchName("RS Puram");
        shop.setCity("Coimbatore");
        shop.setAddress("123 Main St");
        shop.setPincode("641002");

        assertThat(NotificationCopy.shopLabel(shop)).isEqualTo("Diya Biriyani (RS Puram, Coimbatore)");
        assertThat(NotificationCopy.shopLabel((Shop) null)).isEmpty();
    }
}
