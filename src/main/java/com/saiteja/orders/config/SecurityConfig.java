package com.saiteja.orders.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;

@Configuration
public class SecurityConfig {
    @Bean @Profile("local")
    SecurityFilterChain local(HttpSecurity http) throws Exception {
        return common(http).authorizeHttpRequests(a -> a
            .requestMatchers("/actuator/health","/actuator/health/**").permitAll()
            .requestMatchers("/actuator/prometheus","/actuator/info").hasRole("OPS")
            .requestMatchers("/api/v1/orders/**").hasRole("ORDER_USER").anyRequest().denyAll())
            .httpBasic(Customizer.withDefaults()).build();
    }
    @Bean @Profile("local")
    UserDetailsService demoUsers(@Value("${app.demo.password}") String password) {
        var encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        return new InMemoryUserDetailsManager(
            User.withUsername("demo").password(encoder.encode(password)).roles("ORDER_USER","OPS").build(),
            User.withUsername("other").password(encoder.encode(password)).roles("ORDER_USER").build());
    }
    @Bean @Profile("!local")
    SecurityFilterChain production(HttpSecurity http) throws Exception {
        return common(http).authorizeHttpRequests(a -> a
            .requestMatchers("/actuator/health","/actuator/health/**").permitAll()
            .requestMatchers("/actuator/prometheus","/actuator/info").hasAuthority("SCOPE_orders.ops")
            .requestMatchers(HttpMethod.GET,"/api/v1/orders/**").hasAuthority("SCOPE_orders.read")
            .requestMatchers(HttpMethod.POST,"/api/v1/orders/**").hasAuthority("SCOPE_orders.write")
            .anyRequest().denyAll()).oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults())).build();
    }
    private HttpSecurity common(HttpSecurity http) throws Exception {
        return http.csrf(c -> c.disable()).sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
    }
}
