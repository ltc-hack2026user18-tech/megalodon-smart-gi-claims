package com.smartgiclaims.api.platform;

import java.time.Instant;

record PlatformStatusResponse(String service, String status, Instant checkedAt) {}
