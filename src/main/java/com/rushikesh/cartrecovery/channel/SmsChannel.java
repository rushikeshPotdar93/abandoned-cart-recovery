package com.rushikesh.cartrecovery.channel;

/** Mock SMS channel (e.g. Twilio stand-in). */
public final class SmsChannel extends RecordingChannel {

    @Override
    public ChannelType type() {
        return ChannelType.SMS;
    }
}
