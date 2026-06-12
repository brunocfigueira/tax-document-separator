package com.bmad.separator;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;

class SeparatorApplicationTest {

    @Test
    void shouldRunSpringApplicationMain() {
        try (var springApplication = mockStatic(SpringApplication.class)) {
            String[] args = new String[]{"--debug"};

            SeparatorApplication.main(args);

            springApplication.verify(() -> SpringApplication.run(eq(SeparatorApplication.class), eq(args)), times(1));
        }
    }
}

