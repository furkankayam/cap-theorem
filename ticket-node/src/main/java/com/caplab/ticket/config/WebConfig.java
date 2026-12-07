package com.caplab.ticket.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    /** İzleme ekranı tüm node'lara tarayıcıdan doğrudan istek atar. */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**").allowedOrigins("*").allowedMethods("*");
        registry.addMapping("/admin/**").allowedOrigins("*").allowedMethods("*");
    }

    /** Node'lar arası çağrılar: kısa timeout, partition'da hızlı hata versin. */
    @Bean
    public RestClient restClient() {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(500);
        rf.setReadTimeout(1500);
        return RestClient.builder().requestFactory(rf).build();
    }
}
