package com.estetica.config;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final RateLimitFilter rateLimitFilter;

    @Value("${app.swagger.public:false}")
    private boolean swaggerPublic;

    @Value("${app.cors.allowed-origin-patterns:https://agendoousistemas.com.br,https://*.agendoousistemas.com.br,http://localhost:4200,http://localhost:8080,http://127.0.0.1:4200}")
    private String allowedOriginPatterns;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex.authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(jakarta.servlet.http.HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"status\":401,\"error\":\"Unauthorized\",\"detail\":\"Sessão expirada ou não autenticada. Faça login novamente.\"}");
                }))
                .authorizeHttpRequests(auth -> {
                    // Endpoints Públicos
                    auth.requestMatchers("/api/v1/auth/**").permitAll();
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/onboarding/lojista", "/api/v1/onboarding/webhook-asaas").permitAll();
                    auth.requestMatchers(HttpMethod.GET,
                            "/api/v1/onboarding/planos",
                            "/api/v1/onboarding/cupons/validar",
                            "/api/v1/onboarding/tenant/**",
                            "/api/v1/onboarding/verificar-slug",
                            "/api/v1/onboarding/meu-tenant",
                            "/api/v1/onboarding/status-pagamento/**").permitAll();
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/suporte/chamados").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/procedimentos/**").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/profissionais/**").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/disponibilidade/**").permitAll();
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/agendamentos").permitAll();
                    auth.requestMatchers("/api/v1/agendamentos/publico/**").permitAll();

                    // Swagger / OpenAPI (desabilitado publicamente em produção)
                    if (swaggerPublic) {
                        auth.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    } else {
                        auth.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").denyAll();
                    }

                    // Recursos estáticos Frontend, PWA, SPA e Arquivos Enviados (Uploads)
                    auth.requestMatchers("/uploads/**").permitAll();
                    auth.requestMatchers("/", "/index.html", "/manifest.webmanifest", "/sw.js",
                            "/*.js", "/*.css", "/*.ico", "/*.png", "/*.jpg", "/*.svg", "/*.webp",
                            "/assets/**", "/media/**", "/icons/**").permitAll();
                    auth.requestMatchers("/catalogo/**", "/agendar/**", "/confirmar/**", "/meus-agendamentos/**", "/admin/**",
                            "/login/**", "/registrar/**", "/parceiro/**", "/planos/**", "/precos/**", "/contato/**",
                            "/termos-de-uso/**", "/politica-de-privacidade/**").permitAll();

                    // Endpoints protegidos da API (incluindo /api/v1/uploads)
                    auth.requestMatchers("/api/**").authenticated();
                    auth.anyRequest().permitAll();
                })
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        http.headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()));

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOriginPatterns.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
        config.setAllowedOriginPatterns(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Origin", "X-Requested-With", "X-Forwarded-Host"));
        config.setAllowCredentials(true);
        config.setExposedHeaders(List.of("Authorization"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
