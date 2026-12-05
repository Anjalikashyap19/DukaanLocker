package com.shoplocker.fssai.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Stateless Spring Security wiring.
 *
 * <ul>
 *   <li>CSRF disabled — JWT-only REST API has no surface for CSRF.</li>
 *   <li>{@link SessionCreationPolicy#STATELESS} — no HTTP session is ever
 *       created or used; each request carries its own JWT.</li>
 *   <li>{@link JwtAuthenticationFilter} runs before
 *       {@link UsernamePasswordAuthenticationFilter} so a valid Bearer token
 *       populates {@code SecurityContextHolder} ahead of any username/password
 *       flow.</li>
 *   <li>Public endpoints: /api/auth/**, /api/udyam/**, /api/location/**.</li>
 *   <li>Swagger UI / OpenAPI, H2 console and actuator are public ONLY when
 *       {@code app.security.expose-devtools=true} (default false).</li>
 *   <li>ADMIN-only endpoints: shop creation (POST /api/shops), my-shops listing,
 *       manager CRUD, manager-shop assignments.</li>
 *   <li>MANAGER-only endpoint: GET /api/managers/me/shops (listed BEFORE the
 *       ADMIN catch-all so the manager path doesn't get intercepted).</li>
 *   <li>Authenticated (non-role-specific): document listing and upload/re-upload
 *       — access validation happens in the service layer via
 *       {@code ShopAccessService}.</li>
 *   <li>Document streaming endpoints: /api/documents/view and /api/documents/stream
 *       — JWT required, access validation in DocumentStreamService.</li>
 *   <li>{@link JwtAuthenticationEntryPoint} + {@link JwtAccessDeniedHandler}
 *       shape the 401/403 responses into the standard {@code FssaiErrorResponse}
 *       JSON envelope.</li>
 * </ul>
 */
@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final JwtAccessDeniedHandler jwtAccessDeniedHandler;

    @Value("${app.external-url:http://localhost:8082}")
    private String externalUrl;

    @Value("${app.security.expose-devtools:false}")
    private boolean exposeDevtools;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
                          JwtAccessDeniedHandler jwtAccessDeniedHandler) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.jwtAuthenticationEntryPoint = jwtAuthenticationEntryPoint;
        this.jwtAccessDeniedHandler = jwtAccessDeniedHandler;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                  AuthenticationProvider authenticationProvider) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
            .exceptionHandling(ex -> ex
                    .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                    .accessDeniedHandler(jwtAccessDeniedHandler))
            .authorizeHttpRequests(auth -> {
                    // ── Public (no JWT required) ──────────────────────────────
                    List<String> publicPaths = new ArrayList<>(List.of(
                            "/api/auth/**",
                            "/api/udyam/init",
                            "/api/udyam/captcha/**",
                            "/api/udyam/verify",
                            "/api/location/**",
                            "/api/account-setup/**",
                            "/setup",
                            "/setup.html",
                            "/tracker-start"
                    ));
                    // Swagger UI / OpenAPI, H2 console and actuator are ONLY exposed
                    // when app.security.expose-devtools=true (default false). Even with
                    // the dev profile active, production must never run with these open.
                    if (exposeDevtools) {
                        publicPaths.addAll(List.of(
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs",
                                "/v3/api-docs/**",
                                "/webjars/**",
                                "/h2-console/**",
                                "/actuator/**"
                        ));
                    }
                    publicPaths.add("/error");

                    auth
                    .requestMatchers(publicPaths.toArray(new String[0])).permitAll()
                     // ── GST endpoints: verify is public, fetch requires auth ──
                     .requestMatchers(HttpMethod.GET, "/api/gst/verify/**").permitAll()
                     .requestMatchers(HttpMethod.POST, "/api/gst/fetch").authenticated()
                     // ── Udyam endpoints: init, captcha, verify are public; fetch requires auth ──
                     .requestMatchers(HttpMethod.POST, "/api/udyam/fetch").authenticated()
                     // ── FSSAI endpoints: verify is public, fetch requires auth ──
                     .requestMatchers(HttpMethod.GET, "/api/fssai/verify/**").permitAll()
                     .requestMatchers(HttpMethod.POST, "/api/fssai/fetch").authenticated()
                     // ── MANAGER-only (must be BEFORE the ADMIN /api/managers/** catch-all) ──
                    .requestMatchers(HttpMethod.GET, "/api/managers/me/shops").hasRole("MANAGER")
                    // ── ADMIN-only endpoints ──────────────────────────────────
                    .requestMatchers(HttpMethod.POST, "/api/shops").hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/shops/my-shops").hasRole("ADMIN")
                    .requestMatchers("/api/managers/**").hasRole("ADMIN")
                    .requestMatchers("/users/**").hasRole("ADMIN")
                    // ── Authenticated (any valid JWT) — access checked in service layer ──
                    .requestMatchers("/api/business-profile/**").authenticated()
                    .requestMatchers(HttpMethod.GET, "/api/shops/*").authenticated()
                    .requestMatchers(HttpMethod.GET, "/api/shops/*/documents").authenticated()
                    .requestMatchers(HttpMethod.PUT, "/api/shops/*/documents/**").authenticated()
                    // ── Document streaming endpoints (JWT required, access checked in service) ──
                    .requestMatchers("/api/documents/**").authenticated()
                    // ── Notification & device token endpoints (JWT required) ──
                    .requestMatchers("/api/notifications/**").authenticated()
                    .requestMatchers("/api/device-token/**").authenticated()
                    // ── Payment endpoints (JWT required, access checked in service) ──
                    // Easebuzz webhook callback is invoked by the gateway server, not the app:
                    .requestMatchers(HttpMethod.POST, "/api/payments/*/callback").permitAll()
                    .requestMatchers("/api/payments/**").authenticated()
                    // Default: any other application endpoint requires authentication
                    .anyRequest().authenticated();
            })
            .authenticationProvider(authenticationProvider)
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = new ArrayList<>();
        origins.add(externalUrl);
        origins.add("https://dukaanlocker.in");
        origins.add("https://www.dukaanlocker.in");
        // Only include localhost in non-production (when external URL is not a production domain)
        if (!externalUrl.contains("dukaanlocker.com") && !externalUrl.contains("iadv.cloud")) {
            origins.add("http://localhost:8082");
        }
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationProvider authenticationProvider(
            UserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
