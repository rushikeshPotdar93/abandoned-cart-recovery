package com.rushikesh.cartrecovery.channel;

/** Supported delivery channels. New channels plug in via {@code NotificationChannel}. */
public enum ChannelType {
    EMAIL,
    SMS,
    PUSH
}
