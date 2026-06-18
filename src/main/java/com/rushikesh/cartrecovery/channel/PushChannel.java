package com.rushikesh.cartrecovery.channel;

/** Mock push channel (e.g. FCM stand-in). */
public final class PushChannel extends RecordingChannel {

    @Override
    public ChannelType type() {
        return ChannelType.PUSH;
    }
}
