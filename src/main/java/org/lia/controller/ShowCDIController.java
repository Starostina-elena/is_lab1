package org.lia.controller;

import jakarta.inject.Inject;

import org.lia.service.DragonService;
import org.lia.service.PersonService;
import org.lia.service.SomeCDIService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
public class ShowCDIController {
    @Inject
    private SomeCDIService someCDIService;

    @Autowired
    private DragonService dragonService;

    @GetMapping("/cdi")
    public String mixed() {
        return dragonService.getAverageAge() + " --- " + someCDIService.hello();
    }
}
