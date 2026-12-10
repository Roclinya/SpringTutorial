package com.tutorial.SpringTutorial.Config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class CacheManagerInspector {

    private final ApplicationContext context;

    @PostConstruct
    public void inspect() {

        log.info("========== CacheManager Inspector START ==========");

        Map<String, CacheManager> managers =
                context.getBeansOfType(CacheManager.class);

        log.info("CacheManager Bean count: {}", managers.size());

        managers.forEach((name, manager) -> {
            log.info("CacheManager Bean name: {}", name);
            log.info("CacheManager Class: {}", manager.getClass().getName());
        });

        log.info("========== CacheManager Inspector END ==========");
    }
}