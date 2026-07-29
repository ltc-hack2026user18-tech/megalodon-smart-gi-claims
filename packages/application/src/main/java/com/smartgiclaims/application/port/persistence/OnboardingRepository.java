package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.onboarding.Onboarding;
import com.smartgiclaims.domain.OnboardingId;
import com.smartgiclaims.domain.PolicyId;
import java.util.Optional;

public interface OnboardingRepository {
  Optional<Onboarding> findByIdempotencyKey(String idempotencyKey);

  Optional<Onboarding> findById(OnboardingId onboardingId);

  Optional<Onboarding> findByIssuedPolicyId(PolicyId policyId);

  boolean reservePolicy(OnboardingId onboardingId, PolicyId policyId);

  Onboarding save(Onboarding onboarding);
}
