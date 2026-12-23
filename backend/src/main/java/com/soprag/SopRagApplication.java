package com.soprag;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.soprag.mapper")
public class SopRagApplication {

    public static void main(String[] args) {
        SpringApplication.run(SopRagApplication.class, args);
    }
}
