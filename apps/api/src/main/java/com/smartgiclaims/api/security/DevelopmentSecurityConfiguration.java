package com.smartgiclaims.api.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
    name = "smartgi.auth.mode",
    havingValue = "development",
    matchIfMissing = true)
class DevelopmentSecurityConfiguration {
  @Bean
  SecurityFilterChain developmentSecurityFilterChain(HttpSecurity http) throws Exception {
    return http.csrf(csrf -> csrf.disable())
        .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
        .httpBasic(Customizer.withDefaults())
        .build();
  }
}
