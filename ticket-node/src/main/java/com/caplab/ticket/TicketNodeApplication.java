package com.caplab.ticket;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class TicketNodeApplication {
    public static void main(String[] args) {
        SpringApplication.run(TicketNodeApplication.class, args);
    }
}
