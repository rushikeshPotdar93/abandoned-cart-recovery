package com.rushikesh.cartrecovery.channel;

/** Mock email channel (e.g. SendGrid stand-in). */
public final class EmailChannel extends RecordingChannel {

    @Override
    public ChannelType type() {
        return ChannelType.EMAIL;
    }
}
