package com.clearledger.entity.enums;

public enum EventProcessingStatus {
    RECEIVED,
    PROCESSED,
    RETRYING,
    FAILED,
    DEAD_LETTERED
}
