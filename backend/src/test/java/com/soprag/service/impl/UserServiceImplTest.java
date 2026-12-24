package com.soprag.service.impl;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class UserServiceImplTest {

    @Test
    void userRegister() {
        ArrayList<Integer> list = new ArrayList<>();
        list.add(1);
        list.add(2);
        list.add(1);
        list.add(3);
        list.add(2);
        list.add(1);
        Map<Integer, Integer> map = new HashMap<>();
        for (Integer num : list) {
            if (map.containsKey(num)) {
                map.put(num, map.get(num) + 1);
            } else {
                map.put(num, 1);
            }
        }
        map.forEach((key, value) -> {
            System.out.println("" + key + "" + value);
        });
        for (Map.Entry<Integer, Integer> entry : map.entrySet()) {
            System.out.println("" + entry.getKey() + "" + entry.getValue());
        }
    }
    @Test
    void test1(){

    }
}