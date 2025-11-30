package org.lia.service;

import jakarta.inject.Named;
import jakarta.inject.Singleton;

@Named("someCDIService")
@Singleton
public class SomeCDIService {
    public String hello() {
        return "Hello from SomeCDIService!";
    }
}
