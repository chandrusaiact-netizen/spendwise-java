package com.spendwise.seed;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/** Runs only with --app.seed=true (scripts/seed.sh): fills the demo account, then exits. */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty("app.seed")
class SeedRunner implements ApplicationRunner {
    private final DemoData demo;
    private final ConfigurableApplicationContext context;

    @Override
    public void run(ApplicationArguments args) {
        int n = demo.reset();
        log.info("Demo account ready: {} ({} transactions). The password is in README.md.", DemoData.EMAIL, n);
        System.exit(SpringApplication.exit(context));
    }
}
