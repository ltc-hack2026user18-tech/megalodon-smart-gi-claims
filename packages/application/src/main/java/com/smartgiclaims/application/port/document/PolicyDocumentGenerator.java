package com.smartgiclaims.application.port.document;

import com.smartgiclaims.application.document.PolicyDocument;
import com.smartgiclaims.application.document.PolicyDocumentContent;

public interface PolicyDocumentGenerator {
  PolicyDocument generate(PolicyDocumentContent content);
}
