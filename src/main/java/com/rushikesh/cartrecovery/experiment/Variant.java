package com.rushikesh.cartrecovery.experiment;

import static com.rushikesh.cartrecovery.common.Preconditions.requireNonBlank;

import com.rushikesh.cartrecovery.channel.ChannelType;
import java.util.Objects;

/**
 * The experiment treatment resolved for a single send: which channel to use and which template
 * version to render. Resolved at trigger time and never persisted on the job, so experiments can be
 * changed without rescheduling (README §9).
 */
public record Variant(String variantId, ChannelType channel, String templateVersion) {

    public Variant {
        requireNonBlank(variantId, "variantId");
        Objects.requireNonNull(channel, "channel");
        requireNonBlank(templateVersion, "templateVersion");
    }
}
