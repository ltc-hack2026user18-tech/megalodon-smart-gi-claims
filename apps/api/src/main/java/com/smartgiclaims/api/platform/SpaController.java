package com.smartgiclaims.api.platform;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class SpaController {
  @GetMapping({"/", "/customer/**", "/operations/**", "/not-authorized", "/service-unavailable"})
  String index() {
    return "forward:/index.html";
  }
}
