package com.rushikesh.cartrecovery.personalization;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rushikesh.cartrecovery.cart.CartSummary;
import com.rushikesh.cartrecovery.channel.ChannelType;
import com.rushikesh.cartrecovery.experiment.Variant;
import java.util.List;
import org.junit.jupiter.api.Test;

class SimplePersonalizerTest {

    @Test
    void rendersQuantityAndFormattedAmountFromTheSummary() {
        Personalizer personalizer = new SimplePersonalizer();
        CartSummary summary = new CartSummary("cart-1", 3, 2, 4598, List.of());
        Variant variant = new Variant("control", ChannelType.EMAIL, "v1");

        RenderedMessage message = personalizer.render(variant, summary);

        assertTrue(message.title().contains("3"), "title mentions item count");
        assertTrue(message.body().contains("$45.98"), "body has formatted amount");
        assertTrue(message.body().contains("v1"), "body reflects template version");
    }
}
