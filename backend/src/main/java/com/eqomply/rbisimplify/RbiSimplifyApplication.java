package com.eqomply.rbisimplify;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class RbiSimplifyApplication {
    public static void main(String[] args) {
        SpringApplication.run(RbiSimplifyApplication.class, args);
    }
}
