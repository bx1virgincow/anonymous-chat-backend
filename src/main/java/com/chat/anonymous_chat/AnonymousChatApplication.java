package com.chat.anonymous_chat;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AnonymousChatApplication {

	public static void main(String[] args) {
		SpringApplication.run(AnonymousChatApplication.class, args);
	}

}
