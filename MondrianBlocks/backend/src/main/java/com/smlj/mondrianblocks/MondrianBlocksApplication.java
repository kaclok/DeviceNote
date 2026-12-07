package com.smlj.mondrianblocks;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.smlj.mondrianblocks.mapper")
public class MondrianBlocksApplication {

    public static void main(String[] args) {
        SpringApplication.run(MondrianBlocksApplication.class, args);
    }
}
