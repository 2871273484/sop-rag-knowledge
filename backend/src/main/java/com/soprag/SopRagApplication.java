package com.soprag;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@MapperScan("com.soprag.mapper")
public class SopRagApplication {

    public static void main(String[] args) {
        SpringApplication.run(SopRagApplication.class, args);
    }
}
