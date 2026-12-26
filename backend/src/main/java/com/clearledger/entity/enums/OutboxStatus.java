package com.clearledger.entity.enums;

public enum OutboxStatus {
    PENDING,
    PUBLISHED,
    RETRY_SCHEDULED,
    DEAD_LETTERED
}
