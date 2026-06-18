package com.rushikesh.cartrecovery.personalization;

import static com.rushikesh.cartrecovery.common.Preconditions.requireNonBlank;

/** Channel-agnostic rendered notification content. */
public record RenderedMessage(String title, String body) {

    public RenderedMessage {
        requireNonBlank(title, "title");
        requireNonBlank(body, "body");
    }
}
