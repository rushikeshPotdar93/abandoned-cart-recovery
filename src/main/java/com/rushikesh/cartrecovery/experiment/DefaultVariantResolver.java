package com.rushikesh.cartrecovery.experiment;

import com.rushikesh.cartrecovery.channel.ChannelType;
import com.rushikesh.cartrecovery.scheduling.NotificationJob;

/** Minimal resolver: always the control variant on email with template v1. */
public final class DefaultVariantResolver implements VariantResolver {

    private static final Variant CONTROL = new Variant("control", ChannelType.EMAIL, "v1");

    @Override
    public Variant resolve(NotificationJob job) {
        return CONTROL;
    }
}
