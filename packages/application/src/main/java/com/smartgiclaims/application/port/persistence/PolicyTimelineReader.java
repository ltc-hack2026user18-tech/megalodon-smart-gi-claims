package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.timeline.PolicyTimelineEntry;
import com.smartgiclaims.domain.PolicyId;
import java.util.List;

public interface PolicyTimelineReader {
  List<PolicyTimelineEntry> findByPolicyId(PolicyId policyId);
}
