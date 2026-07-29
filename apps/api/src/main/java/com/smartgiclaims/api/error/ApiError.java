package com.smartgiclaims.api.error;

import java.time.Instant;

record ApiError(String code, String message, Instant timestamp) {}
